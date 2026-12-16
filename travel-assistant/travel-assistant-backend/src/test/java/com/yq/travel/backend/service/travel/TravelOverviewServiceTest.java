package com.yq.travel.backend.service.travel;

import com.yq.travel.backend.security.model.SysUserDetails;
import com.yq.travel.backend.service.travel.impl.TravelOverviewServiceImpl;
import com.yq.travel.dao.travel.TravelOverviewDAO;
import com.yq.travel.entity.query.travel.TravelOverviewQuery;
import com.yq.travel.framework.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TravelOverviewServiceTest {
    private final TravelOverviewDAO dao = mock(TravelOverviewDAO.class);
    private final TravelOverviewService service = new TravelOverviewServiceImpl(dao);

    @AfterEach
    void clearIdentity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void missingOperatorOrInvalidStatusNeverWrites() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> service.updateUserStatus(42L, 1)).isInstanceOf(BusinessException.class);
        loginAdmin();
        assertThatThrownBy(() -> service.updateUserStatus(42L, 2)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(dao);
    }

    @Test
    void usesAuthenticatedAdminAndRejectsStaleOrDeletedAccount() {
        loginAdmin();
        when(dao.updateUserStatus(42L, 1, 7L)).thenReturn(1);
        service.updateUserStatus(42L, 1);
        verify(dao).updateUserStatus(42L, 1, 7L);
        assertThatThrownBy(() -> service.updateUserStatus(43L, 1)).isInstanceOf(BusinessException.class);
    }

    @Test
    void invalidOrOverflowingPageIsRejected() {
        assertThatThrownBy(() -> new TravelOverviewQuery(1, 0, null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> new TravelOverviewQuery(Integer.MAX_VALUE, 100, null))
                .isInstanceOf(BusinessException.class);
        assertThat(new TravelOverviewQuery(3, 10, null).getStartRow()).isEqualTo(20);
    }

    @Test
    void unsupportedFiltersAreRejectedBeforeAccessingTheDatabase() {
        var query = new TravelOverviewQuery(1, 10, null);
        query.setStatus(3);
        assertThatThrownBy(() -> service.listUsers(query)).isInstanceOf(BusinessException.class);
        query.setTripStatus("ALL");
        assertThatThrownBy(() -> service.listTrips(query)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(dao);
    }

    private void loginAdmin() {
        SysUserDetails principal = new SysUserDetails();
        principal.setUserId(7L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }
}
