package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseDTO;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseReqDTO;
import com.feijimiao.xianyuassistant.service.QuickPhraseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 快捷短语控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/quick-phrase")
@CrossOrigin(origins = "*")
public class QuickPhraseController {
    
    @Autowired
    private QuickPhraseService quickPhraseService;
    
    /**
     * 获取快捷短语列表
     *
     * @param accountId 账号ID
     * @param category 分类（可选）
     * @return 快捷短语列表
     */
    @GetMapping("/list")
    public ResultObject<List<QuickPhraseDTO>> getQuickPhrases(
            @RequestParam Long accountId,
            @RequestParam(required = false) String category) {
        try {
            log.info("获取快捷短语列表请求: accountId={}, category={}", accountId, category);
            return quickPhraseService.getQuickPhrases(accountId, category);
        } catch (Exception e) {
            log.error("获取快捷短语列表失败", e);
            return ResultObject.failed("获取快捷短语列表失败: " + e.getMessage());
        }
    }
    
    /**
     * 创建快捷短语
     *
     * @param reqDTO 请求参数
     * @return 创建的快捷短语
     */
    @PostMapping("/create")
    public ResultObject<QuickPhraseDTO> createQuickPhrase(@RequestBody QuickPhraseReqDTO reqDTO) {
        try {
            log.info("创建快捷短语请求: accountId={}, content={}", reqDTO.getAccountId(), reqDTO.getContent());
            return quickPhraseService.createQuickPhrase(reqDTO);
        } catch (Exception e) {
            log.error("创建快捷短语失败", e);
            return ResultObject.failed("创建快捷短语失败: " + e.getMessage());
        }
    }
    
    /**
     * 更新快捷短语
     *
     * @param reqDTO 请求参数
     * @return 更新后的快捷短语
     */
    @PostMapping("/update")
    public ResultObject<QuickPhraseDTO> updateQuickPhrase(@RequestBody QuickPhraseReqDTO reqDTO) {
        try {
            log.info("更新快捷短语请求: id={}, content={}", reqDTO.getId(), reqDTO.getContent());
            return quickPhraseService.updateQuickPhrase(reqDTO);
        } catch (Exception e) {
            log.error("更新快捷短语失败", e);
            return ResultObject.failed("更新快捷短语失败: " + e.getMessage());
        }
    }
    
    /**
     * 删除快捷短语
     *
     * @param id 快捷短语ID
     * @return 是否成功
     */
    @DeleteMapping("/delete/{id}")
    public ResultObject<Boolean> deleteQuickPhrase(@PathVariable Long id) {
        try {
            log.info("删除快捷短语请求: id={}", id);
            return quickPhraseService.deleteQuickPhrase(id);
        } catch (Exception e) {
            log.error("删除快捷短语失败", e);
            return ResultObject.failed("删除快捷短语失败: " + e.getMessage());
        }
    }
}