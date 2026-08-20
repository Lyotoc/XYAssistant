package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class XianyuPoiAddressRespDTO {
    private String group;
    private boolean selected;
    private String address;
    private String aoi;
    private String aoiId;
    private String area;
    private String city;
    private Integer divisionId;
    private Boolean isAoi;
    private String latitude;
    private String longitude;
    private String poi;
    private String poiId;
    private String prov;
}
