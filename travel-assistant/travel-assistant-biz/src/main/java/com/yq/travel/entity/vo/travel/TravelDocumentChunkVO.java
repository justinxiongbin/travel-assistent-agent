package com.yq.travel.entity.vo.travel;

import com.yq.travel.entity.domain.travel.TravelDocumentChunkDO;

public record TravelDocumentChunkVO(
        String id, String documentId, Integer indexRevision, Integer chunkNo, String content, String sourceLocator) {

    public static TravelDocumentChunkVO from(TravelDocumentChunkDO chunk) {
        return new TravelDocumentChunkVO(chunk.getId().toString(), chunk.getDocumentId().toString(),
                chunk.getIndexRevision(), chunk.getChunkNo(), chunk.getContent(), chunk.getSourceLocator());
    }
}
