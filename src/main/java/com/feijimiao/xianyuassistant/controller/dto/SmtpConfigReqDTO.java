package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class SmtpConfigReqDTO {
    private Long id;
    private String name;
    private String description;
    private String host;
    private Integer port = 465;
    private String username;
    private String password;
    private String fromAddr;
    private Integer sslEnabled = 1;
}
