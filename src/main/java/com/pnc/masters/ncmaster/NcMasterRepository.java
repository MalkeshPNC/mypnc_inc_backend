package com.pnc.masters.ncmaster;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface NcMasterRepository extends JpaRepository<NcMaster, Long>, JpaSpecificationExecutor<NcMaster> {

    Optional<NcMaster> findByNcNumberIgnoreCase(String ncNumber);

    boolean existsByNcNumberIgnoreCase(String ncNumber);

    boolean existsByNcNumberIgnoreCaseAndNcIdNot(String ncNumber, Long ncId);

    List<NcMaster> findAllByOrderByCreatedAtDesc();

    /** Part columns only, so a similarity scan does not load notes. */
    @Query("""
            SELECT n.ncId, n.ncNumber, n.pcbPartNumber, n.pcbRev, n.pcbaPartNumber, n.pcbaRev
            FROM NcMaster n
            ORDER BY n.createdAt DESC
            """)
    List<Object[]> findPartRows();
}
