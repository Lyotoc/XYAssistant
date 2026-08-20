package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseDTO;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseReqDTO;

import java.util.List;

/**
 * 快捷短语服务接口
 */
public interface QuickPhraseService {
    
    /**
     * 获取快捷短语列表
     *
     * @param accountId 账号ID
     * @param category 分类（可选）
     * @return 快捷短语列表
     */
    ResultObject<List<QuickPhraseDTO>> getQuickPhrases(Long accountId, String category);
    
    /**
     * 创建快捷短语
     *
     * @param reqDTO 请求参数
     * @return 创建的快捷短语
     */
    ResultObject<QuickPhraseDTO> createQuickPhrase(QuickPhraseReqDTO reqDTO);
    
    /**
     * 更新快捷短语
     *
     * @param reqDTO 请求参数
     * @return 更新后的快捷短语
     */
    ResultObject<QuickPhraseDTO> updateQuickPhrase(QuickPhraseReqDTO reqDTO);
    
    /**
     * 删除快捷短语
     *
     * @param id 快捷短语ID
     * @return 是否成功
     */
    ResultObject<Boolean> deleteQuickPhrase(Long id);
}