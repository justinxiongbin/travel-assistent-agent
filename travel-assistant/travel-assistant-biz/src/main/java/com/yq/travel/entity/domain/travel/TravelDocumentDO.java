package com.yq.travel.entity.domain.travel;

import com.yq.travel.framework.arch.contract.BaseDO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("TravelDocumentDO")
public class TravelDocumentDO extends BaseDO {

    private Long knowledgeBaseId;
    private Long districtId;
    private String knowledgeBaseName;
    private String cityName;
    private String fileName;
    private String fileType;
    private String objectKey;
    private String source;
    private Integer status;
    private Integer indexRevision;
    private Integer indexState;
    private Integer progressPercent;
    private String failureReason;
}
