// 账号名称最多字符数，与后端账户字段一致
export const USERNAME_LIMIT = 20;
// 昵称和游戏名称最多字符数
export const NAME_LIMIT = 50;
// 邮箱最多字符数，与账户字段一致
export const EMAIL_LIMIT = 60;
// 电话最多字符数
export const PHONE_LIMIT = 20;
// 个人签名最多字符数
export const SIGNATURE_LIMIT = 200;
// 注册和管理员创建账户时的密码最多字符数
export const REGISTER_PASSWORD_LIMIT = 60;
// 修改密码时的新密码最多字符数，沿用原接口要求
export const CHANGE_PASSWORD_LIMIT = 20;
// 图片验证码的字符数
export const CAPTCHA_LENGTH = 4;
// 一次性重置码包含 UUID 的分隔符
export const RECOVERY_CODE_LENGTH = 36;
// 游戏编号最多字符数
export const GAME_NUMBER_LIMIT = 20;
// 游戏分类最多字符数
export const GAME_CATEGORY_LIMIT = 50;
// 游戏介绍最多字符数
export const GAME_DESCRIPTION_LIMIT = 1000;
// 游戏入口路径最多字符数
export const GAME_PATH_LIMIT = 255;
// 单款游戏每次正式通关奖励的最大整数，与后端 GameplayRules 一致
export const GAME_REWARD_LIMIT = 1000;
// 管理员填写分数和秒数时的最大整数
export const RECORD_NUMBER_LIMIT = 2147483647;
