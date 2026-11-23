package com.g01.club.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j / OpenAPI 3 文档配置，访问 /doc.html
 */
@Configuration
public class Knife4jConfig {

    private static final String SECURITY_SCHEME = "Authorization";

    @Bean
    public OpenAPI g01OpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("G01 社团活动与经费申请平台 API")
                        .description("活动申请 → 审核 → 经费审批 → 活动执行 → 结项报销 全流程接口文档")
                        .version("v1.0.0")
                        .contact(new Contact().name("G01 课程设计组")))
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .in(SecurityScheme.In.HEADER)
                                .name(SECURITY_SCHEME)))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME));
    }
}
