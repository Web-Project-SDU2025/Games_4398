package cn.edu.sdu.java.server.services;

import cn.edu.sdu.java.server.models.*;
import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.payload.response.DataResponse;
import cn.edu.sdu.java.server.repositorys.*;
import cn.edu.sdu.java.server.util.CommonMethod;
import cn.edu.sdu.java.server.util.DateTimeTool;
import cn.edu.sdu.java.server.util.FieldLimits;
import cn.edu.sdu.java.server.util.ProfileAvatar;
import cn.edu.sdu.java.server.util.AccountFields;
import cn.edu.sdu.java.server.util.AdminQueryRules;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/**
 * 用户账户管理服务
 *
 * 处理账户的增删改查、资料修改、角色变更等操作
 * 删除账户时会同步清理游戏库、收藏和游戏记录，保持数据一致性
 */
@Service
public class GameUserService {
    private final UserRepository userRepository;
    private final UserTypeRepository userTypeRepository;
    private final GameRecordRepository gameRecordRepository;
    private final PasswordEncoder encoder;
    private final BlockcoinWalletRepository walletRepository;
    private final MessageService messages;

    /**
     * 依赖注入
     * 保存账户、角色和记录仓库，密码加密复用同一个编码器保证一致性
     */
    public GameUserService(UserRepository userRepository, UserTypeRepository userTypeRepository,
                           GameRecordRepository gameRecordRepository, PasswordEncoder encoder,
                           BlockcoinWalletRepository walletRepository, MessageService messages) {
        this.userRepository = userRepository;
        this.userTypeRepository = userTypeRepository;
        this.gameRecordRepository = gameRecordRepository;
        this.encoder = encoder;
        this.walletRepository = walletRepository;
        this.messages = messages;
    }

    /**
     * 比对资料变更字段
     * 返回发生变化的字段名列表，通知消息里会显示这些字段名
     * 不显示具体的邮箱和电话，保护隐私
     */
    private List<String> profileChanges(User user, DataRequest request) {
        List<String> changes = new ArrayList<String>();
        if (request.getData().containsKey("name") && !Objects.equals(user.getName(), request.getString("name"))) {
            changes.add("昵称");
        }
        if (request.getData().containsKey("email") && !Objects.equals(user.getEmail(), request.getString("email"))) {
            changes.add("邮箱");
        }
        if (request.getData().containsKey("phone") && !Objects.equals(user.getPhone(), request.getString("phone"))) {
            changes.add("电话");
        }
        if (request.getData().containsKey("signature") && !Objects.equals(user.getSignature(), request.getString("signature"))) {
            changes.add("个性签名");
        }
        return changes;
    }

    /**
     * 发送资料变更通知
     * 一次保存操作只发一条消息，列出所有变更的字段
     * 角色变更会额外显示当前身份
     */
    private void notifyChanges(User user, List<String> changes) {
        if (changes.isEmpty()) {
            return;
        }
        String content = "已更新：" + String.join("、", changes);
        if (changes.contains("账户身份")) {
            String role = "游戏用户";
            if ("ROLE_ADMIN".equals(user.getUserType().getName())) {
                role = "管理员";
            }
            content = content + "\n当前身份：" + role;
        }
        messages.notifyAccount("profile:" + UUID.randomUUID(), user.getUserId(), "账户资料变更", content);
    }

    /**
     * 应用资料修改
     * 把请求里的新资料写入用户对象，账号和密码在其他接口处理
     */
    private void applyProfile(User user, DataRequest request) {
        if (request.getData().containsKey("name")) {
            user.setName(request.getString("name"));
        }
        if (request.getData().containsKey("email")) {
            user.setEmail(request.getString("email"));
        }
        if (request.getData().containsKey("phone")) {
            user.setPhone(request.getString("phone"));
        }
        if (request.getData().containsKey("signature")) {
            user.setSignature(request.getString("signature"));
        }
    }

    /**
     * 将账户对象整理成前端需要的资料对象
     * @param user 要转换的账户
     * @return 包含账号、昵称、联系方式和角色的 Map
     */
    public Map<String, Object> getAccountInfo(User user) {
        Map<String, Object> info = new HashMap<>();
        info.put("userId", user.getUserId());
        info.put("username", user.getUserName());
        info.put("name", user.getName());
        info.put("email", user.getEmail());
        info.put("phone", user.getPhone());
        info.put("role", user.getUserType().getName());
        info.put("signature", user.getSignature());
        info.put("createTime", user.getCreateTime());
        info.put("lastLoginTime", user.getLastLoginTime());
        info.put("loginCount", user.getLoginCount());
        return info;
    }

    /** 查询账户资料及余额、游戏和记录数量，读取列表时保持钱包原值 */
    @Transactional(readOnly = true)
    public DataResponse getGameUserList(DataRequest request) {
        Object searchField = request.get("search");
        if (searchField != null && (!(searchField instanceof String)
                || ((String) searchField).length() > AdminQueryRules.MAX_SEARCH_LENGTH)) {
            return CommonMethod.getReturnMessageError("账号搜索条件无效或过长");
        }
        String search = request.getString("search");
        if (search == null) {
            search = "";
        }
        List<Map<String, Object>> accounts = new ArrayList<>();
        Map<Integer, Long> balances = new HashMap<Integer, Long>();
        for (BlockcoinWallet wallet : walletRepository.findAll()) {
            balances.put(wallet.getUserId(), wallet.getBalance());
        }
        for (User user : userRepository.findAll()) {
            String name = user.getName();
            if (name == null) {
                name = "";
            }
            if (user.getUserName().contains(search) || name.contains(search)) {
                Map<String, Object> info = getAccountInfo(user);
                info.put("balance", balances.get(user.getUserId()));
                info.put("gameCount", user.getGames().size());
                info.put("favoriteCount", user.getFavorites().size());
                info.put("recordCount", gameRecordRepository.countByUserUserId(user.getUserId()));
                accounts.add(info);
            }
        }
        return CommonMethod.getReturnData(accounts);
    }

    /**
     * 查询当前登录账户的个人资料
     * @return 当前账户资料
     */
    @Transactional(readOnly = true)
    public DataResponse getMyProfile() {
        Integer userId = CommonMethod.getUserId();
        User user = userRepository.findById(userId).orElseThrow();
        Map<String, Object> info = getAccountInfo(user);
        info.put("avatar", ProfileAvatar.display(user.getPhoto()));
        return CommonMethod.getReturnData(info);
    }

    /**
     * 创建新账户
     * 支持创建管理员或普通用户，密码会加密存储
     * 创建成功后发送欢迎通知
     */
    @Transactional
    public DataResponse createAccount(DataRequest request) {
        String username = request.getString("username");
        String password = request.getString("password");
        String nameKey = "name";
        if (request.get(nameKey) == null) {
            nameKey = "perName";
        }
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return CommonMethod.getReturnMessageError("账号和密码不能为空");
        }
        if (!AccountFields.validUsername(request.get("username"))) {
            return CommonMethod.getReturnMessageError("账号最多 20 个字符，可使用字母、数字、下划线、点和短横线");
        }
        if (!AccountFields.validPassword(request.get("password"), FieldLimits.PASSWORD)) {
            return CommonMethod.getReturnMessageError("密码不能为空，最多 60 个字符且不能超过 72 个 UTF-8 字节");
        }
        String problem = AccountFields.profileError(request, nameKey);
        if (!problem.isEmpty()) {
            return CommonMethod.getReturnMessageError(problem);
        }
        String name = request.getString(nameKey);
        if (userRepository.existsByUserName(username)) {
            return CommonMethod.getReturnMessageError("账号已经存在");
        }
        String role = request.getString("role");
        if (!"ROLE_ADMIN".equals(role) && !"ROLE_GAME_USER".equals(role)) {
            return CommonMethod.getReturnMessageError("请选择游戏用户或管理员");
        }
        User user = new User();
        user.setName(name);
        user.setEmail(request.getString("email"));
        user.setPhone(request.getString("phone"));
        user.setSignature(request.getString("signature"));
        user.setUserName(username);
        user.setPassword(encoder.encode(password));
        user.setUserType(userTypeRepository.findByName(role));
        user.setCreateTime(DateTimeTool.parseDateTime(new Date()));
        user.setLoginCount(0);
        userRepository.save(user);
        messages.notifyAccount("welcome:" + user.getUserId(), user.getUserId(),
            "账户通知", "欢迎使用 4398 游戏平台");
        return CommonMethod.getReturnMessageOK();
    }

    // 保存账户资料，普通用户只能修改自己的资料
    /**
     * 保存账户的个人资料，管理员可以指定 userId 修改其他账户
     * @param request data 中包含 userId、昵称、邮箱、电话和签名
     * @return 保存成功或失败的响应
     */
    @Transactional
    public DataResponse saveProfile(DataRequest request) {
        String problem = AccountFields.profileError(request, "name");
        if (!problem.isEmpty()) {
            return CommonMethod.getReturnMessageError(problem);
        }
        Integer userId = CommonMethod.getUserId();
        boolean admin = "ROLE_ADMIN".equals(CommonMethod.getRoleName());
        if (admin && request.get("userId") != null) {
            userId = AccountFields.integer(request, "userId");
        }
        if (userId == null || userId < 1) {
            return CommonMethod.getReturnMessageError("账号编号无效");
        }
        Optional<User> found = userRepository.findById(userId);
        if (found.isEmpty()) {
            return CommonMethod.getReturnMessageError("账号不存在");
        }
        User user = found.get();
        List<String> changes = profileChanges(user, request);
        // 只有明确提交头像变更时才更新图片，旧版表单仍可单独保存文字
        if (request.get("avatarChange") != null) {
            byte[] nextPhoto;
            try {
                nextPhoto = ProfileAvatar.decode(request.getString("avatarChange"));
            } catch (IllegalArgumentException error) {
                return CommonMethod.getReturnMessageError("请选择有效的头像图片");
            }
            if (!Arrays.equals(user.getPhoto(), nextPhoto)) {
                user.setPhoto(nextPhoto);
                changes.add("头像");
            }
        }
        applyProfile(user, request);
        userRepository.save(user);
        notifyChanges(user, changes);
        if (request.get("avatarChange") != null) {
            return CommonMethod.getReturnData(Map.of("avatar", ProfileAvatar.display(user.getPhoto())));
        }
        return CommonMethod.getReturnMessageOK();
    }

    /**
     * 删除账户
     * 会同步清理游戏库、收藏和游戏记录
     * 保护系统admin账户和当前登录账户不能删
     */
    @Transactional
    public DataResponse deleteAccount(DataRequest request) {
        Integer userId = AccountFields.integer(request, "userId");
        if (userId == null || userId < 1) {
            return CommonMethod.getReturnMessageError("请选择有效的账号");
        }
        if (userId.equals(CommonMethod.getUserId())) {
            return CommonMethod.getReturnMessageError("不能删除当前账号");
        }
        Optional<User> found = userRepository.findById(userId);
        if (found.isEmpty()) {
            return CommonMethod.getReturnMessageError("账号不存在");
        }
        User user = found.get();
        if ("admin".equalsIgnoreCase(user.getUserName())) {
            return CommonMethod.getReturnMessageError("系统管理员 admin 不可删除");
        }
        user.getGames().clear();
        user.getFavorites().clear();
        userRepository.saveAndFlush(user);
        gameRecordRepository.deleteByUserUserId(userId);
        gameRecordRepository.flush();
        userRepository.delete(user);
        userRepository.flush();
        return CommonMethod.getReturnMessageOK();
    }

    /**
     * 管理员修改账户信息
     * 可以修改资料和角色，系统admin和当前账号的管理员身份不能取消
     */
    @Transactional
    public DataResponse saveAccount(DataRequest request) {
        String problem = AccountFields.profileError(request, "name", false);
        if (!problem.isEmpty()) {
            return CommonMethod.getReturnMessageError(problem);
        }
        Integer id = AccountFields.integer(request, "userId");
        if (id == null || id < 1) {
            return CommonMethod.getReturnMessageError("请选择要修改的账号");
        }
        Optional<User> found = userRepository.findById(id);
        if (found.isEmpty()) {
            return CommonMethod.getReturnMessageError("账号不存在");
        }
        String role = request.getString("role");
        if (!"ROLE_ADMIN".equals(role) && !"ROLE_GAME_USER".equals(role)) {
            return CommonMethod.getReturnMessageError("请选择有效的账户身份");
        }
        User user = found.get();
        if (("admin".equalsIgnoreCase(user.getUserName()) || id.equals(CommonMethod.getUserId()))
                && !"ROLE_ADMIN".equals(role)) {
            return CommonMethod.getReturnMessageError("不能取消系统 admin 或当前账号的管理员身份");
        }
        List<String> changes = profileChanges(user, request);
        if (!user.getUserType().getName().equals(role)) {
            changes.add("账户身份");
        }
        applyProfile(user, request);
        user.setUserType(userTypeRepository.findByName(role));
        userRepository.save(user);
        notifyChanges(user, changes);
        return CommonMethod.getReturnMessageOK();
    }
}
