package com.pnc.masters.task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface TaskFileRepository extends JpaRepository<TaskFile, Long> {

    List<TaskFile> findByTaskIdOrderByFileIdAsc(Long taskId);

    List<TaskFile> findByTaskIdInOrderByFileIdAsc(Collection<Long> taskIds);

    @Query("""
            SELECT f.taskId, COUNT(f)
            FROM TaskFile f
            WHERE f.taskId IN :taskIds
            GROUP BY f.taskId
            """)
    List<Object[]> countByTaskId(@Param("taskIds") Collection<Long> taskIds);
}
