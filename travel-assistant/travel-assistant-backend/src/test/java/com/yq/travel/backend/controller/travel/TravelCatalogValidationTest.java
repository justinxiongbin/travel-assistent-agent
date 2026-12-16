package com.yq.travel.backend.controller.travel;

import com.yq.travel.backend.service.travel.TravelKnowledgeBaseService;
import com.yq.travel.backend.service.travel.TravelCatalogStatusService;
import com.yq.travel.dao.travel.TravelCatalogStatusDAO;
import com.yq.travel.entity.dto.travel.TravelStatusDTO;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 不依赖数据库 CHECK，验证通过实际 MVC 绑定后才进入写入服务。 */
class TravelCatalogValidationTest {
    private static final String PATH = "/api/v1/admin/travel-knowledge-bases";
    private final TravelKnowledgeBaseService service = mock(TravelKnowledgeBaseService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new TravelKnowledgeBaseController(service, mock(), mock()))
            .build();

    @Test
    void editRejectsInvalidValuesBeforeCallingService() throws Exception {
        var result = mvc.perform(put(PATH + "/1").contentType(MediaType.APPLICATION_JSON).content("""
                {"districtId":-1,"name":"  "}
                """)).andExpect(status().isBadRequest()).andReturn();
        assertThat(result.getResolvedException()).isInstanceOfSatisfying(MethodArgumentNotValidException.class,
                ex -> assertThat(ex.getBindingResult().getFieldErrors()).extracting(error -> error.getField())
                        .containsExactlyInAnyOrder("districtId", "name"));
        verifyNoInteractions(service);
    }

    @Test
    void createRequiresCityAndName() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"districtId":430100,"name":"长沙游玩攻略"}
                """)).andExpect(status().isBadRequest());
        mvc.perform(put(PATH + "/1").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"任意类型"}
                """)).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
        when(service.insert(any())).thenReturn(Response.writeSuccess(1L));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"districtId":430100,"name":"景点攻略"}
                """)).andExpect(status().isOk());
        verify(service).insert(any());
    }

    @Test
    void invalidStatusNeverReachesMapper() {
        var dao = mock(TravelCatalogStatusDAO.class);
        var controller = new TravelCatalogStatusController(new TravelCatalogStatusService(dao));
        var form = new TravelStatusDTO();
        form.setStatus(2);
        assertThatThrownBy(() -> controller.knowledgeBase(1L, form))
                .isInstanceOf(BusinessException.class).hasMessageContaining("状态");
        verifyNoInteractions(dao);
    }
}
