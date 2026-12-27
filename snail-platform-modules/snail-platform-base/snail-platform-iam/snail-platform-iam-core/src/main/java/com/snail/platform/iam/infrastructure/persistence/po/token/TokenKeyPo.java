package com.snail.platform.iam.infrastructure.persistence.po.token;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 平台令牌签发密钥持久化对象，对应 iam_token_key（平台级表）。
 *
 * <p>不继承 AuditablePo：本表无租户列、无逻辑删除与乐观锁（退役走状态流转，版本由
 * uk_token_key_version 唯一键约束），审计五列保留以通过框架审计填充。</p>
 */
@TableName("iam_token_key")
public class TokenKeyPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 密钥 ID，platform-{keyVersion}，JWT header kid。 */
    private String kid;

    /** 密钥版本，单调递增；签发恒用最大 ACTIVE 版本。 */
    private Integer keyVersion;

    /** 签名算法，P0 固定 RS256。 */
    private String algorithm;

    /** 密钥位数，P0 固定 2048。 */
    private Integer keyBits;

    /** 信封加密私钥（PKCS#8 PEM 密文）；source=CONFIG 时为 null。 */
    private byte[] privateCipher;

    /** 信封密钥版本；source=CONFIG 时为 null。 */
    private Integer privateKeyVersion;

    /** 公钥 JWK JSON（kty/n/e/kid），JWKS 端点直接输出。 */
    private String publicJwk;

    /** 密钥来源：AUTO_GENERATED / CONFIG。 */
    private String source;

    /** 状态：ACTIVE / RETIRED。 */
    private String status;

    /** 启用时刻。 */
    private Instant activatedAt;

    /** 退役时刻；宽限期计算基准，ACTIVE 时为 null。 */
    private Instant retiredAt;

    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 创建人显示名，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 创建时间，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;

    /** 更新人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;

    /** 更新时间，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Instant updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getKid() {
        return kid;
    }

    public void setKid(String kid) {
        this.kid = kid;
    }

    public Integer getKeyVersion() {
        return keyVersion;
    }

    public void setKeyVersion(Integer keyVersion) {
        this.keyVersion = keyVersion;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public Integer getKeyBits() {
        return keyBits;
    }

    public void setKeyBits(Integer keyBits) {
        this.keyBits = keyBits;
    }

    public byte[] getPrivateCipher() {
        return privateCipher;
    }

    public void setPrivateCipher(byte[] privateCipher) {
        this.privateCipher = privateCipher;
    }

    public Integer getPrivateKeyVersion() {
        return privateKeyVersion;
    }

    public void setPrivateKeyVersion(Integer privateKeyVersion) {
        this.privateKeyVersion = privateKeyVersion;
    }

    public String getPublicJwk() {
        return publicJwk;
    }

    public void setPublicJwk(String publicJwk) {
        this.publicJwk = publicJwk;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getActivatedAt() {
        return activatedAt;
    }

    public void setActivatedAt(Instant activatedAt) {
        this.activatedAt = activatedAt;
    }

    public Instant getRetiredAt() {
        return retiredAt;
    }

    public void setRetiredAt(Instant retiredAt) {
        this.retiredAt = retiredAt;
    }

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }

    public Long getUpdaterId() {
        return updaterId;
    }

    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }

    public Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(Instant updateTime) {
        this.updateTime = updateTime;
    }
}
