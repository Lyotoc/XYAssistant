package com.feijimiao.xianyuassistant.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class NotificationSmtpConfig {
    private Long id;
    private String name;
    private String description;
    private String host;
    private Integer port;
    private String username;
    private String password;
    private String fromAddr;
    private Integer sslEnabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
