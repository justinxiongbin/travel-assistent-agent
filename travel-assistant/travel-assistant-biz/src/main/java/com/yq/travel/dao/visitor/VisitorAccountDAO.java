package com.yq.travel.dao.visitor;

import com.yq.travel.entity.domain.visitor.VisitorAccountDO;
import org.apache.ibatis.annotations.Param;

public interface VisitorAccountDAO {
    VisitorAccountDO findByName(@Param("username") String username, @Param("lock") boolean lock);
    int insertAccount(VisitorAccountDO account);
    int setCreator(@Param("userId") long userId);
    int deleteExpired(@Param("userId") long userId);
    int issueToken(@Param("tokenHash") String tokenHash, @Param("userId") long userId,
                   @Param("epoch") long epoch);
    VisitorAccountDO authenticate(@Param("tokenHash") String tokenHash, @Param("lock") boolean lock);
    int revokeToken(@Param("tokenHash") String tokenHash);
}
