package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseDTO;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseReqDTO;
import com.feijimiao.xianyuassistant.entity.XianyuQuickPhrase;
import com.feijimiao.xianyuassistant.mapper.XianyuQuickPhraseMapper;
import com.feijimiao.xianyuassistant.service.QuickPhraseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 快捷短语服务实现
 */
@Slf4j
@Service
public class QuickPhraseServiceImpl implements QuickPhraseService {
    
    @Autowired
    private XianyuQuickPhraseMapper quickPhraseMapper;
    
    @Override
    public ResultObject<List<QuickPhraseDTO>> getQuickPhrases(Long accountId, String category) {
        try {
            if (accountId == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            
            List<XianyuQuickPhrase> phrases;
            if (category != null && !category.isEmpty()) {
                phrases = quickPhraseMapper.findByCategory(accountId, category);
            } else {
                phrases = quickPhraseMapper.findByAccountId(accountId);
            }
            
            List<QuickPhraseDTO> dtoList = new ArrayList<>();
            for (XianyuQuickPhrase phrase : phrases) {
                QuickPhraseDTO dto = new QuickPhraseDTO();
                BeanUtils.copyProperties(phrase, dto);
                dtoList.add(dto);
            }
            
            return ResultObject.success(dtoList);
            
        } catch (Exception e) {
            log.error("获取快捷短语列表失败: accountId={}, category={}", accountId, category, e);
            return ResultObject.failed("获取快捷短语列表失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<QuickPhraseDTO> createQuickPhrase(QuickPhraseReqDTO reqDTO) {
        try {
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            if (reqDTO.getContent() == null || reqDTO.getContent().isEmpty()) {
                return ResultObject.validateFailed("content不能为空");
            }
            
            XianyuQuickPhrase phrase = new XianyuQuickPhrase();
            phrase.setAccountId(reqDTO.getAccountId());
            phrase.setContent(reqDTO.getContent());
            phrase.setCategory(reqDTO.getCategory());
            phrase.setSortOrder(reqDTO.getSortOrder() != null ? reqDTO.getSortOrder() : 0);
            
            quickPhraseMapper.insert(phrase);
            
            QuickPhraseDTO dto = new QuickPhraseDTO();
            BeanUtils.copyProperties(phrase, dto);
            
            return ResultObject.success(dto);
            
        } catch (Exception e) {
            log.error("创建快捷短语失败: accountId={}, content={}", reqDTO.getAccountId(), reqDTO.getContent(), e);
            return ResultObject.failed("创建快捷短语失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<QuickPhraseDTO> updateQuickPhrase(QuickPhraseReqDTO reqDTO) {
        try {
            if (reqDTO.getId() == null) {
                return ResultObject.validateFailed("id不能为空");
            }
            if (reqDTO.getContent() == null || reqDTO.getContent().isEmpty()) {
                return ResultObject.validateFailed("content不能为空");
            }
            
            XianyuQuickPhrase phrase = quickPhraseMapper.findById(reqDTO.getId());
            if (phrase == null) {
                return ResultObject.failed("快捷短语不存在");
            }
            
            phrase.setContent(reqDTO.getContent());
            phrase.setCategory(reqDTO.getCategory());
            phrase.setSortOrder(reqDTO.getSortOrder() != null ? reqDTO.getSortOrder() : 0);
            
            quickPhraseMapper.update(phrase);
            
            QuickPhraseDTO dto = new QuickPhraseDTO();
            BeanUtils.copyProperties(phrase, dto);
            
            return ResultObject.success(dto);
            
        } catch (Exception e) {
            log.error("更新快捷短语失败: id={}", reqDTO.getId(), e);
            return ResultObject.failed("更新快捷短语失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<Boolean> deleteQuickPhrase(Long id) {
        try {
            if (id == null) {
                return ResultObject.validateFailed("id不能为空");
            }
            
            XianyuQuickPhrase phrase = quickPhraseMapper.findById(id);
            if (phrase == null) {
                return ResultObject.failed("快捷短语不存在");
            }
            
            quickPhraseMapper.deleteById(id);
            
            return ResultObject.success(true);
            
        } catch (Exception e) {
            log.error("删除快捷短语失败: id={}", id, e);
            return ResultObject.failed("删除快捷短语失败: " + e.getMessage());
        }
    }
}