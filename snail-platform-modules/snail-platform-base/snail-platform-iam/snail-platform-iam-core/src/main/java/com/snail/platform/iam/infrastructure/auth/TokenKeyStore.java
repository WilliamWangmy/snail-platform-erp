package com.snail.platform.iam.infrastructure.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.token.TokenKeyMapper;
import com.snail.platform.iam.infrastructure.persistence.po.token.TokenKeyPo;
import com.snail.platform.iam.infrastructure.security.IamCryptoService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 平台令牌签发密钥存取：加载 ACTIVE 密钥、计算可发布公钥集并收口轮换事务。
 *
 * <p>不变量：任一时刻至多一行 ACTIVE（轮换事务内先退役旧行再插入新行）；
 * 私钥只以信封密文落库，明文只在调用方内存中出现。</p>
 */
@Component
public class TokenKeyStore {

    /** ACTIVE 状态值。 */
    private static final String STATUS_ACTIVE = "ACTIVE";
    /** RETIRED 状态值。 */
    private static final String STATUS_RETIRED = "RETIRED";

    /** 模块级 Mapper 获取入口。 */
    private final IamPersistence persistence;
    /** 信封加解密服务，私钥落库前加密、加载后解密。 */
    private final IamCryptoService crypto;
    /** IAM 模块事务模板，轮换在此收口。 */
    private final IamTransactions transactions;

    /**
     * 创建密钥存取组件。
     *
     * @param persistence 模块级 Mapper 获取入口
     * @param crypto 信封加解密服务
     * @param transactions IAM 模块事务模板
     */
    public TokenKeyStore(IamPersistence persistence, IamCryptoService crypto, IamTransactions transactions) {
        this.persistence = persistence;
        this.crypto = crypto;
        this.transactions = transactions;
    }

    /**
     * 获取密钥 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return TokenKeyMapper 代理
     */
    private TokenKeyMapper mapper() {
        return persistence.mapper(TokenKeyMapper.class);
    }

    /**
     * 加载当前签发密钥：ACTIVE 中 keyVersion 最大的一行。
     *
     * @return 签发密钥，库中无 ACTIVE 密钥时为空
     */
    public Optional<TokenKeyPo> loadActive() {
        return Optional.ofNullable(mapper().selectOne(new LambdaQueryWrapper<TokenKeyPo>()
                .eq(TokenKeyPo::getStatus, STATUS_ACTIVE)
                .orderByDesc(TokenKeyPo::getKeyVersion)
                .last("LIMIT 1")));
    }

    /**
     * 计算可发布公钥集：ACTIVE + 宽限期内 RETIRED（旧令牌验签过渡）。
     *
     * @param graceSeconds 退役宽限期（秒）
     * @return 密钥行列表
     */
    public List<TokenKeyPo> listPublishable(long graceSeconds) {
        Instant graceDeadline = Instant.now().minusSeconds(graceSeconds);
        return mapper().selectList(new LambdaQueryWrapper<TokenKeyPo>()
                // ACTIVE 全量；RETIRED 仅退役时刻仍在宽限期内
                .and(w -> w.eq(TokenKeyPo::getStatus, STATUS_ACTIVE)
                        .or(o -> o.eq(TokenKeyPo::getStatus, STATUS_RETIRED)
                                .gt(TokenKeyPo::getRetiredAt, graceDeadline))));
    }

    /**
     * 轮换密钥：同一事务内退役全部 ACTIVE 行并插入新 ACTIVE 行。
     *
     * <p>私钥明文只在本方法内存中出现，落库前经信封加密；并发插入由
     * uk_token_key_version 唯一键兜底。</p>
     *
     * @param kid 新密钥 ID（platform-{keyVersion}）
     * @param keyVersion 新密钥版本
     * @param privatePem 私钥 PKCS#8 PEM 明文，方法返回后不再保留
     * @param publicJwkJson 公钥 JWK JSON
     * @return 新密钥行
     */
    public TokenKeyPo rotate(String kid, int keyVersion, String privatePem, String publicJwkJson) {
        return transactions.execute(() -> {
            // 1) 退役全部 ACTIVE 行，记录退役时刻作为宽限期基准
            Instant now = Instant.now();
            mapper().update(null, new LambdaUpdateWrapper<TokenKeyPo>()
                    .eq(TokenKeyPo::getStatus, STATUS_ACTIVE)
                    .set(TokenKeyPo::getStatus, STATUS_RETIRED)
                    .set(TokenKeyPo::getRetiredAt, now));
            // 2) 插入新 ACTIVE 行，私钥信封加密落库
            IamCryptoService.EncryptedSecret secret = crypto.encryptSecret(privatePem);
            TokenKeyPo po = new TokenKeyPo();
            po.setKid(kid);
            po.setKeyVersion(keyVersion);
            po.setAlgorithm("RS256");
            po.setKeyBits(2048);
            po.setPrivateCipher(secret.cipher());
            po.setPrivateKeyVersion(secret.keyVersion());
            po.setPublicJwk(publicJwkJson);
            po.setSource("AUTO_GENERATED");
            po.setStatus(STATUS_ACTIVE);
            po.setActivatedAt(now);
            mapper().insert(po);
            return po;
        });
    }

    /**
     * 返回下一个密钥版本号：当前最大版本 + 1，无密钥时从 1 开始。
     *
     * @return 新密钥版本
     */
    public int nextKeyVersion() {
        TokenKeyPo latest = mapper().selectOne(new LambdaQueryWrapper<TokenKeyPo>()
                .orderByDesc(TokenKeyPo::getKeyVersion)
                .last("LIMIT 1"));
        return latest == null ? 1 : latest.getKeyVersion() + 1;
    }

    /**
     * 解密密钥行中的私钥信封密文。
     *
     * @param po 密钥行
     * @return 私钥 PKCS#8 PEM 明文
     */
    public String decryptPrivatePem(TokenKeyPo po) {
        return crypto.decryptSecret(po.getPrivateCipher());
    }
}
