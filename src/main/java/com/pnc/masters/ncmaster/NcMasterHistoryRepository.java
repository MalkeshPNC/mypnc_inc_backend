package com.pnc.masters.ncmaster;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NcMasterHistoryRepository extends JpaRepository<NcMasterHistory, Long> {

    List<NcMasterHistory> findAllByNcIdOrderByChangedAtDescHistoryIdDesc(Long ncId);
}
