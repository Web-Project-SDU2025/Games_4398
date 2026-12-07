package cn.edu.sdu.java.server;

import cn.edu.sdu.java.server.models.Game;
import cn.edu.sdu.java.server.models.GameRecord;
import cn.edu.sdu.java.server.models.User;
import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.payload.response.DataResponse;
import cn.edu.sdu.java.server.repositorys.GameRecordRepository;
import cn.edu.sdu.java.server.repositorys.GameRepository;
import cn.edu.sdu.java.server.repositorys.UserRepository;
import cn.edu.sdu.java.server.services.GameUserService;
import cn.edu.sdu.java.server.services.BaseService;
import cn.edu.sdu.java.server.services.UserDetailsImpl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Map;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

/** 验证账户合并后的资料与关联，测试数据随事务回滚 */
@SpringBootTest
@Transactional
class UserMergeTests {
    @Autowired
    private UserRepository users;
    @Autowired
    private GameRepository games;
    @Autowired
    private GameRecordRepository records;
    @Autowired
    private GameUserService service;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate database;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private BaseService baseService;

    /** 将指定开发账户放入认证上下文，调用方在 finally 中清理身份 */
    private void signIn(Integer userId) {
        User user = users.findById(userId).orElseThrow();
        UserDetailsImpl details = UserDetailsImpl.build(user);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                details, null, details.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    /** 创建带资料的测试账户，创建失败时由断言报告 */
    private User createAccount() {
        DataRequest request = new DataRequest();
        request.add("username", "merge_check");
        request.add("password", "Test123!");
        request.add("name", "合并验证");
        request.add("email", "merge@example.com");
        request.add("signature", "验证签名");
        request.add("role", "ROLE_GAME_USER");
        assertEquals(0, service.createAccount(request).getCode());
        return users.findByUserName("merge_check").orElseThrow();
    }

    /** 核对头像提交、持久化、非法图片拒绝和恢复默认，测试账户在事务结束后回滚 */
    @Test
    void profileAvatarSurvivesReloadAndTextEdits() throws Exception {
        User user = createAccount();
        signIn(user.getUserId());
        try {
            BufferedImage picture = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            assertTrue(ImageIO.write(picture, "jpeg", stream));
            String encoded = Base64.getEncoder().encodeToString(stream.toByteArray());
            String avatar = "data:image/jpeg;base64," + encoded;
            DataRequest form = new DataRequest();
            form.add("userId", 1);
            form.add("name", "头像测试");
            form.add("avatarChange", avatar);
            DataResponse response = service.saveProfile(form);
            assertEquals(0, response.getCode());
            Map<?, ?> saved = (Map<?, ?>) response.getData();
            assertEquals(avatar, saved.get("avatar"));
            users.flush();
            entityManager.clear();
            Map<?, ?> viewed = (Map<?, ?>) service.getMyProfile().getData();
            assertEquals(avatar, viewed.get("avatar"));

            // 只改昵称的请求可继续使用原头像，不合法的图片不能覆盖它
            DataRequest textEdit = new DataRequest();
            textEdit.add("name", "新昵称");
            assertEquals(0, service.saveProfile(textEdit).getCode());
            form.add("avatarChange", "data:image/jpeg;base64,AQID");
            assertEquals(1, service.saveProfile(form).getCode());
            viewed = (Map<?, ?>) service.getMyProfile().getData();
            assertEquals(avatar, viewed.get("avatar"));
            assertEquals("新昵称", viewed.get("name"));
            form.add("avatarChange", "");
            assertEquals(0, service.saveProfile(form).getCode());
            users.flush();
            entityManager.clear();
            viewed = (Map<?, ?>) service.getMyProfile().getData();
            assertEquals("", viewed.get("avatar"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** 核对新账户的资料、头像和密码哈希，旧表数量应为零 */
    @Test
    void newAccountStoresAllProfileFieldsInOneTable() {
        User user = createAccount();
        Integer userId = user.getUserId();
        byte[] photo = new byte[] {1, 2, 3, 4};
        user.setPhoto(photo);
        user.setGender("1");
        user.setBirthday("2000-01-01");
        user.setAddress("验证地址");
        user.setIntroduce("验证简介");
        users.saveAndFlush(user);
        entityManager.clear();
        User saved = users.findById(userId).orElseThrow();
        assertEquals("合并验证", saved.getName());
        assertEquals("merge@example.com", saved.getEmail());
        assertEquals("验证签名", saved.getSignature());
        assertEquals("1", saved.getGender());
        assertEquals("2000-01-01", saved.getBirthday());
        assertEquals("验证地址", saved.getAddress());
        assertEquals("验证简介", saved.getIntroduce());
        assertArrayEquals(photo, saved.getPhoto());
        assertTrue(encoder.matches("Test123!", saved.getPassword()));
        Integer oldTables = database.queryForObject(
                "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('person','game_user')",
                Integer.class);
        assertEquals(0, oldTables);
    }

    /** 普通用户提交其他账号编号时仍只更新本人资料 */
    @Test
    void ordinaryUserCannotEditAnotherAccount() {
        signIn(2);
        try {
            User administrator = users.findById(1).orElseThrow();
            String originalName = administrator.getName();
            DataRequest request = new DataRequest();
            request.add("userId", 1);
            request.add("name", "自己的新昵称");
            request.add("email", "self@example.com");
            request.add("signature", "新的签名");
            assertEquals(0, service.saveProfile(request).getCode());
            users.flush();
            entityManager.clear();
            assertEquals(originalName, users.findById(1).orElseThrow().getName());
            User current = users.findById(2).orElseThrow();
            assertEquals("自己的新昵称", current.getName());
            assertEquals("新的签名", current.getSignature());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** 删除账户时清理关联记录，游戏实体继续保留 */
    @Test
    void deletingAccountRemovesItsRelationsAndKeepsGame() {
        User user = createAccount();
        Integer userId = user.getUserId();
        Game game = new Game();
        game.setNum("merge-game");
        game.setName("验证游戏");
        games.saveAndFlush(game);
        Integer gameId = game.getGameId();
        user.getGames().add(game);
        user.getFavorites().add(game);
        users.saveAndFlush(user);
        GameRecord record = new GameRecord();
        record.setUser(user);
        record.setGame(game);
        record.setScore(100);
        record.setDurationSeconds(30);
        record.setPlayedAt(LocalDateTime.now());
        records.saveAndFlush(record);
        entityManager.clear();
        User saved = users.findById(userId).orElseThrow();
        assertEquals(1, saved.getGames().size());
        assertEquals(1, saved.getFavorites().size());
        assertEquals(1, records.findByUserUserIdOrderByPlayedAtDesc(userId).size());
        signIn(1);
        try {
            DataRequest request = new DataRequest();
            request.add("userId", userId);
            assertEquals(0, service.deleteAccount(request).getCode());
            entityManager.flush();
            entityManager.clear();
            assertFalse(users.existsById(userId));
            assertTrue(games.existsById(gameId));
            assertTrue(records.findByUserUserIdOrderByPlayedAtDesc(userId).isEmpty());
            assertEquals(0, database.queryForObject("SELECT COUNT(*) FROM user_game WHERE user_id=?", Integer.class, userId));
            assertEquals(0, database.queryForObject("SELECT COUNT(*) FROM game_favorite WHERE user_id=?", Integer.class, userId));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** 检查简单密码、旧密码错误、最大长度及空输入分支 */
    @Test
    void passwordChangeAcceptsSimplePasswordsAndLimitsMaximumLength() {
        User account = createAccount();
        Integer userId = account.getUserId();
        signIn(userId);
        try {
            DataRequest request = new DataRequest();
            request.add("oldPassword", "Test123!");
            request.add("newPassword", "1");
            assertEquals(0, baseService.updatePassword(request).getCode());
            users.flush();
            entityManager.clear();
            assertTrue(encoder.matches("1", users.findById(userId).orElseThrow().getPassword()));

            request.add("oldPassword", "wrong");
            request.add("newPassword", "abc");
            assertEquals(1, baseService.updatePassword(request).getCode());

            request.add("oldPassword", "1");
            request.add("newPassword", "abcdefghijklmnopqrst");
            assertEquals(0, baseService.updatePassword(request).getCode());
            request.add("oldPassword", "abcdefghijklmnopqrst");
            request.add("newPassword", "abcdefghijklmnopqrstu");
            assertEquals(1, baseService.updatePassword(request).getCode());
            request.add("newPassword", "");
            assertEquals(1, baseService.updatePassword(request).getCode());
            users.flush();
            entityManager.clear();
            assertTrue(encoder.matches("abcdefghijklmnopqrst", users.findById(userId).orElseThrow().getPassword()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
