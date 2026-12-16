package com.yq.travel.service.visitor.impl;

import com.yq.travel.dao.visitor.VisitorAccountDAO;
import com.yq.travel.entity.domain.visitor.VisitorAccountDO;
import com.yq.travel.entity.dto.visitor.AuthSession;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class VisitorAccountServiceImpl implements VisitorAccountService {

    private static final String FORMAT = "pbkdf2-sha256-600000";
    private static final String GUEST_PREFIX = "guest_";
    private static final Pattern TOKEN = Pattern.compile("Bearer [A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final VisitorAccountDAO accounts;

    private final TransactionTemplate transactions;

    /**
     * 校验完整的注册资料，同一事务创建账号、回填审计字段并签发令牌。
     *
     * @param username 用户名
     * @param password 待派生的密码
     * @param nickname 展示昵称
     * @return 首次登录令牌与个人资料
     */
    @Override
    public AuthSession register(String username, String password, String nickname) {
        String name = validateCredentials(username, password);
        if (isReserved(name)) {
            throw new VisitorException(400, "账号不能以 guest_ 开头");
        }
        String displayName = nickname == null ? "" : nickname.strip();
        if (displayName.isEmpty() || displayName.length() > 64 || displayName.chars().anyMatch(Character::isISOControl)) {
            throw new VisitorException(400, "请输入 1–64 位有效昵称");
        }

        // 口令派生在事务外完成，失败时不写入任何账号或会话。
        VisitorAccountDO created = new VisitorAccountDO();
        created.setUsername(name);
        created.setNickname(displayName);
        String salt = randomKey(16);
        created.setPasswordHash(FORMAT + ":" + salt + ":" + Base64.getEncoder().encodeToString(derive(password, salt)));

        return transactions.execute(status -> {
            // 唯一索引裁决并发注册，不覆盖已存在的资料。
            try {
                if (accounts.insertAccount(created) != 1 || created.getId() == null) {
                    throw new IllegalStateException("Failed to create visitor");
                }
            } catch (DuplicateKeyException ex) {
                throw new VisitorException(409, "该账号已注册，请直接登录");
            }
            if (accounts.setCreator(created.getId()) != 1) {
                throw new IllegalStateException("Failed to initialize visitor audit fields");
            }
            return issueSession(created);
        });
    }

    /**
     * 校验已有账号的密码，不创建或覆盖用户资料。
     *
     * @param username 用户名
     * @param password 登录密码
     * @return 本次登录令牌和用户资料
     */
    @Override
    public AuthSession login(String username, String password) {
        String name = validateCredentials(username, password);
        VisitorAccountDO previous = accounts.findByName(name, false);
        // 未注册的用户名也执行相同的密码派生，不通过错误信息区分账号是否存在。
        String[] parts = previous == null ? new String[0] : previous.getPasswordHash().split(":", -1);
        String salt = parts.length == 3 ? parts[1] : randomKey(16);
        if (!matches(parts, derive(password, salt)) || isReserved(name)) {
            throw new VisitorException(401, "账号或密码不正确");
        }
        return transactions.execute(status -> issueSession(previous));
    }

    /**
     * 校验用户名和密码的公共格式，仅清理用户名的首尾空白。
     *
     * @param username 提交的用户名
     * @param password 原始密码
     * @return 规范化后的用户名
     */
    private static String validateCredentials(String username, String password) {
        String name = username == null ? "" : username.strip();
        if (name.isEmpty() || name.length() > 64 || name.chars().anyMatch(Character::isISOControl)) {
            throw new VisitorException(400, "请输入 1–64 位有效账号");
        }
        if (password == null || password.length() < 8 || password.length() > 128 || password.isBlank()) {
            throw new VisitorException(400, "密码需为 8–128 位，不能全为空格");
        }

        return name;
    }

    /**
     * 在注册或登录事务中锁定账号并签发令牌。
     *
     * @param expected 刚创建或已通过密码校验的账号
     * @return 已持久化令牌对应的登录结果
     */
    private AuthSession issueSession(VisitorAccountDO expected) {
        // 加锁后再次核对账号、密码和会话版本，拒绝校验期间发生的停用或凭据变更。
        VisitorAccountDO account = accounts.findByName(expected.getUsername(), true);
        if (account == null || account.getStatus() != 0) {
            throw new VisitorException(403, "账号已停用");
        }
        if (!account.getId().equals(expected.getId()) || !account.getPasswordHash().equals(expected.getPasswordHash())
                || account.getSessionEpoch() != expected.getSessionEpoch()) {
            throw unauthorized();
        }
        // 终端仅收到一次原始令牌，数据库只保存令牌摘要。
        String token = randomKey(32);
        accounts.deleteExpired(account.getId());
        if (accounts.issueToken(digest(token), account.getId(), account.getSessionEpoch()) != 1) {
            throw new IllegalStateException("Failed to create visitor session");
        }
        return new AuthSession(token, principal(account).profile());
    }

    /**
     * 验证会话所属的正式账号，拒绝历史匿名身份。
     *
     * @param authorization 请求中的 Bearer 认证头
     * @param lock 是否同时锁定账号及会话
     * @return 已验证的用户身份
     */
    @Override
    public Principal identity(String authorization, boolean lock) {
        VisitorAccountDO account = accounts.authenticate(tokenHash(authorization), lock);
        if (account == null || isReserved(account.getUsername())) {
            throw unauthorized();
        }
        return principal(account);
    }

    /**
     * 仅撤销当前设备的令牌，不删除账号或会话内容。
     *
     * @param authorization 请求中的 Bearer 认证头
     */
    @Override
    public void logout(String authorization) {
        accounts.revokeToken(tokenHash(authorization));
    }

    /**
     * 识别历史匿名账号专用前缀，禁止注册、登录和凭旧令牌继续使用。
     *
     * @param name 用户名
     * @return 是否属于保留命名空间
     */
    private static boolean isReserved(String name) {
        return name.regionMatches(true, 0, GUEST_PREFIX, 0, GUEST_PREFIX.length());
    }

    /**
     * 将持久化账号转换为不含敏感凭据的身份信息。
     *
     * @param account 已验证的用户账号
     * @return 含账号资料和工作区状态的身份
     */
    private static Principal principal(VisitorAccountDO account) {
        String avatar = account.getAvatar() == null ? null : Base64.getEncoder().encodeToString(account.getAvatar());
        return new Principal(account.getId(), account.getUsername(), account.getNickname(), avatar,
                account.getWorkspaceVersion(), account.getActiveChat(), account.isMemoryEnabled());
    }

    /**
     * 校验认证头格式后提取令牌摘要。
     *
     * @param authorization 请求中的 Bearer 认证头
     * @return 数据库中使用的令牌摘要
     */
    private static String tokenHash(String authorization) {
        if (authorization == null || !TOKEN.matcher(authorization).matches()) {
            throw unauthorized();
        }
        return digest(authorization.substring(7));
    }

    /**
     * 统一返回无效或已撤销的会话错误。
     *
     * @return 登录失效业务异常
     */
    private static VisitorException unauthorized() {
        return new VisitorException(401, "登录已失效，请重新登录");
    }

    /**
     * 使用安全随机源生成盐或令牌。
     *
     * @param length 随机字节数
     * @return 不带填充的 Base64URL 文本
     */
    private static String randomKey(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 计算令牌摘要，避免在数据库存储原始凭据。
     *
     * @param token 原始登录令牌
     * @return 十六进制 SHA-256 摘要
     */
    private static String digest(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * 验证已存的密码摘要，未知格式或损坏的数据均拒绝登录。
     *
     * @param parts 已存密码的算法、盐和派生值
     * @param derived 本次提交密码的派生值
     * @return 两次派生值是否一致
     */
    private static boolean matches(String[] parts, byte[] derived) {
        if (parts.length != 3 || !FORMAT.equals(parts[0])) {
            return false;
        }
        try {
            return MessageDigest.isEqual(Base64.getDecoder().decode(parts[2]), derived);
        } catch (IllegalArgumentException invalidHash) {
            return false;
        }
    }

    /**
     * 沿用历史密码格式，直接使用盐文本的 UTF-8 字节派生密码。
     *
     * @param password 提交的密码
     * @param salt Base64URL 编码的随机盐
     * @return 密码派生值
     */
    private static byte[] derive(String password, String salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt.getBytes(StandardCharsets.UTF_8), 600_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 unavailable", ex);
        } finally {
            spec.clearPassword();
        }
    }

}
