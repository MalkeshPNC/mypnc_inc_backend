UPDATE tbltask_assignees
SET status = 'CREATED'
WHERE status IS NULL OR status = '';

UPDATE tbltask_reviewers
SET status = 'CREATED'
WHERE status IS NULL OR status = '';
