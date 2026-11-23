package com.g01.club.service.impl.sms;

import com.aliyun.dypnsapi20170525.Client;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeRequest;
import com.aliyun.dypnsapi20170525.models.SendSmsVerifyCodeResponse;
import com.aliyun.teaopenapi.models.Config;
import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.service.SmsSender;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 阿里云「号码认证服务 → 短信认证（PNVS）」发送通道。
 *
 * <p>个人开发者唯一可行的正规通道：个人实名账号即可用，**不需要企业资质、不需要自己申请签名和模板**，
 * 系统赠送一套签名 + 标准验证码模板（两者必须配套使用）。
 *
 * <p><b>验证码由谁生成</b>：{@code SendSmsVerifyCode} 的 {@code TemplateParam} 支持传入
 * {@code ${code}} / {@code ${min}} 变量，因此我们把本地生成的 6 位码放进模板参数下发，
 * 并设置 {@code returnVerifyCode=false}（无需云端回传）。这样「短信里的码 = Redis 里存的码」，
 * 校验逻辑完全由本项目的 Redis 计数/限错/一次性消费负责，不依赖云端校验接口。
 *
 * <p>注意：{@code returnVerifyCode=true} 时阿里云会自行生成验证码并回传，那是另一种用法；
 * 本实现**不采用**该模式，源码中的 {@code expectedCode} 才是实际下发的值。
 *
 * <p>启用方式：
 * <pre>
 * SMS_PROVIDER=aliyun-pnvs
 * ALIYUN_SMS_AK_ID=...
 * ALIYUN_SMS_AK_SECRET=...
 * ALIYUN_SMS_SIGN_NAME=控制台赠送的签名名称
 * ALIYUN_SMS_TEMPLATE_CODE=控制台赠送的模板编号
 * SMS_DEBUG=false          # 接了真实通道必须关闭，否则验证码会回传前端
 * </pre>
 */
@Component
@Slf4j
@ConditionalOnProperty(name = "g01.sms.provider", havingValue = "aliyun-pnvs")
public class AliyunPnvsSmsSender implements SmsSender {

    @Value("${g01.sms.aliyun.access-key-id:}")
    private String accessKeyId;

    @Value("${g01.sms.aliyun.access-key-secret:}")
    private String accessKeySecret;

    @Value("${g01.sms.aliyun.sign-name:}")
    private String signName;

    @Value("${g01.sms.aliyun.template-code:}")
    private String templateCode;

    @Value("${g01.sms.aliyun.endpoint:dypnsapi.aliyuncs.com}")
    private String endpoint;

    private Client client;

    @PostConstruct
    public void init() {
        if (blank(accessKeyId) || blank(accessKeySecret)) {
            throw new IllegalStateException(
                    "SMS_PROVIDER=aliyun-pnvs 但未配置 AccessKey：请设置 ALIYUN_SMS_AK_ID / ALIYUN_SMS_AK_SECRET");
        }
        if (blank(signName) || blank(templateCode)) {
            throw new IllegalStateException(
                    "SMS_PROVIDER=aliyun-pnvs 但未配置签名/模板：请在号码认证服务控制台复制系统赠送的"
                            + "签名名称与模板编号，设置 ALIYUN_SMS_SIGN_NAME / ALIYUN_SMS_TEMPLATE_CODE");
        }
        try {
            Config config = new Config()
                    .setAccessKeyId(accessKeyId)
                    .setAccessKeySecret(accessKeySecret);
            config.endpoint = endpoint;
            this.client = new Client(config);
            log.info("阿里云短信认证通道初始化完成 endpoint={} sign={} template={}",
                    endpoint, signName, templateCode);
        } catch (Exception ex) {
            throw new IllegalStateException("阿里云短信认证客户端初始化失败：" + ex.getMessage(), ex);
        }
    }

    @Override
    public String send(String phone, String expectedCode, long ttlSeconds) {
        // validTime 单位「分钟」，我们的 TTL 是秒
        long validMinutes = Math.max(1, Math.round(ttlSeconds / 60.0));
        SendSmsVerifyCodeRequest request = new SendSmsVerifyCodeRequest()
                .setPhoneNumber(phone)
                // 赠送签名与赠送模板必须配套使用，不可自定义
                .setSignName(signName)
                .setTemplateCode(templateCode)
                .setCodeLength(6L)
                .setCodeType(1L)
                .setValidTime(validMinutes)
                .setInterval(60L)
                // 赠送模板形如「您的验证码为${code}，${min}分钟内有效」，两个变量都必须传，
                // 否则阿里云返回 400 TemplateParam is mandatory。
                // 传入我们自己生成的验证码，既满足模板变量要求，又保证下发的码与 Redis 里的一致。
                .setTemplateParam(buildTemplateParam(expectedCode, validMinutes))
                .setReturnVerifyCode(false);
        try {
            SendSmsVerifyCodeResponse response = client.sendSmsVerifyCode(request);
            String respCode = response.getBody() == null ? null : response.getBody().getCode();
            if (!"OK".equals(respCode)) {
                String msg = response.getBody() == null ? "无返回体" : response.getBody().getMessage();
                log.error("阿里云短信认证发送失败 phone={} code={} message={}", mask(phone), respCode, msg);
                throw new BusinessException(ResultCode.SYSTEM_ERROR, "短信发送失败：" + msg);
            }
            // returnVerifyCode=false 时阿里云正常不回传验证码；即使未来 SDK 回传，
            // 短信正文也由 TemplateParam 决定，因此始终以 expectedCode 作为实际下发的码。
            String verifyCode = response.getBody().getModel() == null
                    ? null : response.getBody().getModel().getVerifyCode();
            if (verifyCode != null && !verifyCode.isBlank() && !verifyCode.equals(expectedCode)) {
                log.warn("阿里云回传验证码与 TemplateParam 不一致，已忽略回传值（短信内容以模板参数为准）");
            }
            log.info("阿里云短信认证已发送 phone={} validMinutes={}", mask(phone), validMinutes);
            return expectedCode;
        } catch (BusinessException ex) {
            throw ex;
        } catch (com.aliyun.tea.TeaException ex) {
            // 把云厂商的错误翻成可执行的提示：403 基本都是 RAM 没授权，其余把原始原因带出来便于排查
            String detail = ex.getMessage() == null ? "" : ex.getMessage();
            log.error("阿里云短信认证调用失败 phone={} detail={}", mask(phone), detail);
            if (detail.contains("403") || detail.contains("not authorized")) {
                throw new BusinessException(ResultCode.SYSTEM_ERROR,
                        "短信通道未授权：请为 RAM 用户添加 AliyunDypnsFullAccess 权限");
            }
            throw new BusinessException(ResultCode.SYSTEM_ERROR,
                    "短信发送失败（" + shortDetail(detail) + "）");
        } catch (Exception ex) {
            log.error("阿里云短信认证调用异常 phone={}", mask(phone), ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "短信发送失败，请稍后重试");
        }
    }

    /** 赠送模板统一使用 ${code} 与 ${min} 两个变量 */
    private String buildTemplateParam(String code, long validMinutes) {
        return "{\"code\":\"" + code + "\",\"min\":\"" + validMinutes + "\"}";
    }

    /** 截取错误详情里有意义的那一段，避免把整段调用栈塞给前端 */
    private String shortDetail(String detail) {
        String s = detail.replace("\n", " ").trim();
        return s.length() <= 80 ? s : s.substring(0, 80) + "…";
    }

    @Override
    public String provider() {
        return "aliyun-pnvs";
    }

    private boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private String mask(String phone) {
        if (phone == null || phone.length() < 11) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}
