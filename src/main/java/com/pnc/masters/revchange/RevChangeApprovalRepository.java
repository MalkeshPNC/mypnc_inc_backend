package com.pnc.masters.revchange;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RevChangeApprovalRepository extends JpaRepository<RevChangeApproval, RevChangeApproval.Key> {

    List<RevChangeApproval> findByRequestId(Long requestId);

    List<RevChangeApproval> findByRequestIdIn(Collection<Long> requestIds);
}
