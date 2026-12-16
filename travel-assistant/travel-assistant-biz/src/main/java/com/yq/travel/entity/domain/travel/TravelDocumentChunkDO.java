package com.yq.travel.entity.domain.travel;

import com.yq.travel.framework.arch.contract.BaseDO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("TravelDocumentChunkDO")
public class TravelDocumentChunkDO extends BaseDO {

    private Long documentId;
    private Integer indexRevision;
    private Integer chunkNo;
    private String content;
    private String sourceLocator;
}
