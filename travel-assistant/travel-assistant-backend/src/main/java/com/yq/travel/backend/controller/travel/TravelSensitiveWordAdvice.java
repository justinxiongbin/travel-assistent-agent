package com.yq.travel.backend.controller.travel;

import com.yq.travel.entity.dto.travel.TravelSensitiveWordDTO;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.arch.contract.ResultCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.Validator;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 只扩展敏感词的输入规则和重复提示，不改变其他资料的 CRUD 约定。 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = TravelSensitiveWordController.class)
public class TravelSensitiveWordAdvice {
    @InitBinder
    public void configure(WebDataBinder binder, HttpServletRequest request) {
        if ("GET".equals(request.getMethod())) {
            binder.setAllowedFields("word", "status", "curPage", "pageSize");
            binder.registerCustomEditor(String.class, "word", new StringTrimmerEditor(true));
            return;
        }
        if (!(binder.getTarget() instanceof TravelSensitiveWordDTO form)) {
            return;
        }
        if (form.getWord() != null) {
            form.setWord(form.getWord().strip());
        }
        boolean creating = "POST".equals(request.getMethod());
        binder.addValidators(Validator.forInstanceOf(TravelSensitiveWordDTO.class, (dto, errors) -> {
            String word = dto.getWord();
            if (word == null ? creating : word.isEmpty()) {
                errors.rejectValue("word", "required", "敏感词不能为空");
            } else if (word != null && word.codePointCount(0, word.length()) > 100) {
                errors.rejectValue("word", "length", "敏感词不能超过 100 个字符");
            }
            String remark = dto.getRemark();
            if (remark != null && remark.codePointCount(0, remark.length()) > 255) {
                errors.rejectValue("remark", "length", "备注不能超过 255 个字符");
            }
        }));
    }

    // 唯一索引统一处理并发新增和编辑冲突，不回显数据库错误或具体词条。
    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Result<Void> duplicateWord() {
        return Result.failed(ResultCode.INTEGRITY_CONSTRAINT_VIOLATION, "敏感词已存在，请检查已有词条（含停用）");
    }
}
