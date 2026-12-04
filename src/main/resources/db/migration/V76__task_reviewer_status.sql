ALTER TABLE tbltask_reviewers
    ADD COLUMN status VARCHAR(20) NULL;

UPDATE tbltask_reviewers
SET status = 'CREATED'
WHERE status IS NULL;
