package com.yq.travel.backend.controller.travel;

import com.yq.travel.assembler.dovsvo.travel.TravelSensitiveWordVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.travel.TravelSensitiveWordDTOQueryConverterAssembler;
import com.yq.travel.backend.service.travel.TravelSensitiveWordService;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TravelSensitiveWordControllerTest {
    private static final String PATH = "/api/v1/admin/travel-sensitive-words";
    private final TravelSensitiveWordService service = mock(TravelSensitiveWordService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TravelSensitiveWordController(
            service, new TravelSensitiveWordDTOQueryConverterAssembler(), new TravelSensitiveWordVODOConverterAssembler()))
            .setControllerAdvice(new TravelSensitiveWordAdvice()).build();

    @Test
    void normalizesInputWithoutChangingCaseAndAllowsClearingRemark() throws Exception {
        when(service.insert(any())).thenReturn(Response.writeSuccess(42L));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"word":"  Sample Word　","remark":"说明"}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.data").value("42"));
        verify(service).insert(argThat(form -> "Sample Word".equals(form.getWord())));
        when(service.updateById(eq(42L), any())).thenReturn(Response.writeSuccess());
        mvc.perform(put(PATH + "/42").contentType(MediaType.APPLICATION_JSON).content("""
                {"word":" Word ","remark":""}
                """)).andExpect(status().isOk());
        verify(service).updateById(eq(42L), argThat(form -> "Word".equals(form.getWord()) && "".equals(form.getRemark())));
    }

    @Test
    void rejectsBlankOrOversizedFieldsBeforeWriting() throws Exception {
        for (String body : List.of("{}", "{\"word\":\"   \"}", "{\"word\":\"" + "a".repeat(101) + "\"}",
                "{\"word\":\"测试\",\"remark\":\"" + "a".repeat(256) + "\"}")) {
            mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(put(PATH + "/42").contentType(MediaType.APPLICATION_JSON).content("{\"word\":\"　\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void listTrimsSearchAndExcludesDeletedWords() throws Exception {
        when(service.queryForPage(any())).thenReturn(PagedResponse.writeSuccess(List.of(), null));
        mvc.perform(get(PATH).param("word", " Test ").param("status", "1").param("isDelete", "1"))
                .andExpect(status().isOk());
        verify(service).queryForPage(argThat(query -> "Test".equals(query.getWord())
                && query.getIsDelete() == 0 && query.getStatus() == 1));
    }

    @Test
    void duplicateReturnsActionableMessageInsteadOfSql() throws Exception {
        when(service.insert(any())).thenThrow(new DuplicateKeyException("uk_sensitive_word_key"));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{\"word\":\"test\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.msg").value("敏感词已存在，请检查已有词条（含停用）"));
    }
}
