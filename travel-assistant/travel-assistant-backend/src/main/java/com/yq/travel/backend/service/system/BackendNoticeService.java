package com.yq.travel.backend.service.system;

public interface BackendNoticeService {

    boolean revokeNotice(Long id);

    boolean publishNotice(Long id);

    boolean deleteNotices(String ids);

}
