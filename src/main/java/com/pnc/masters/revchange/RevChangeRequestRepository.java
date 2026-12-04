package com.pnc.masters.revchange;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RevChangeRequestRepository extends JpaRepository<RevChangeRequest, Long> {

    List<RevChangeRequest> findAllByOrderByCreatedAtDescRequestIdDesc();

    Optional<RevChangeRequest> findByTaskId(Long taskId);

    boolean existsByTaskId(Long taskId);

    boolean existsByNcIdAndStatus(Long ncId, String status);

    Optional<RevChangeRequest> findFirstByNcIdAndStatusOrderByCreatedAtDescRequestIdDesc(Long ncId, String status);

    @Query("select distinct request.ncId from RevChangeRequest request where request.status = :status")
    List<Long> findNcIdsByStatus(@Param("status") String status);
}
