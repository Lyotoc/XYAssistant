package com.feijimiao.xianyuassistant.service;

import lombok.Value;

public interface XianyuUserProfileService {
    Profile fetchPeerProfile(Long accountId, String cid, int sessionType);

    @Value
    class Profile {
        String name;
        String avatar;
    }
}
