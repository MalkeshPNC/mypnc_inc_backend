package com.pnc.masters.ncmaster;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PcbaNoteRepository extends JpaRepository<PcbaNote, Long> {

    Optional<PcbaNote> findByPcbaPartNumberIgnoreCase(String pcbaPartNumber);

    @Query("""
            SELECT n FROM PcbaNote n
            WHERE LOWER(TRIM(n.pcbaPartNumber)) IN :parts
            """)
    List<PcbaNote> findByPartKeys(@Param("parts") Collection<String> parts);
}
