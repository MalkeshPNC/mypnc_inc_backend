package com.pnc.masters.task;

public record TaskAssigneeStatusChanged(Long taskId, Long userId, String status) {
}
