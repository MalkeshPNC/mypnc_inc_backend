CREATE TABLE tblnc_master_history (
    history_id BIGINT NOT NULL AUTO_INCREMENT,
    nc_id BIGINT NOT NULL,
    field_name VARCHAR(40) NOT NULL,
    old_value TEXT NULL,
    new_value TEXT NULL,
    changed_by_user_id BIGINT NULL,
    changed_by_name VARCHAR(200) NOT NULL,
    changed_at DATETIME NOT NULL,
    PRIMARY KEY (history_id),
    KEY idx_nc_master_history_nc (nc_id, history_id)
);
