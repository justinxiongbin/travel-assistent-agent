package com.yq.travel.dao.travel;

import com.yq.travel.entity.domain.travel.TravelDocumentChunkDO;
import com.yq.travel.entity.domain.travel.TravelIndexJobDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface TravelIndexDAO {
    List<TravelIndexJobDO> pending(@Param("document") boolean document);

    int claim(@Param("document") boolean document, @Param("job") TravelIndexJobDO job);

    boolean active(@Param("document") boolean document, @Param("job") TravelIndexJobDO job);

    boolean stillCurrent(@Param("document") boolean document, @Param("job") TravelIndexJobDO job);

    int progress(@Param("document") boolean document, @Param("job") TravelIndexJobDO job,
                 @Param("state") int state, @Param("percent") int percent, @Param("reason") String reason);

    int release(@Param("document") boolean document, @Param("job") TravelIndexJobDO job);

    int recover(@Param("document") boolean document);

    List<Long> deleted(@Param("document") boolean document);

    int markClean(@Param("document") boolean document, @Param("id") long id);

    int insertChunks(@Param("job") TravelIndexJobDO job, @Param("chunks") List<TravelDocumentChunkDO> chunks);

    List<TravelDocumentChunkDO> chunks(@Param("job") TravelIndexJobDO job);

    int removeOldChunks(@Param("id") long id, @Param("beforeRevision") long beforeRevision);

    TravelIndexJobDO nextReady(@Param("document") boolean document, @Param("after") long after);

    int requeueMissing(@Param("document") boolean document, @Param("job") TravelIndexJobDO job);
}
