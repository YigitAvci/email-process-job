package com.techton.emailprocessjob.adapters;

import java.util.List;

public interface WorkflowAdapter {
    void triggerWorkflow(Long internalInboxId, List<String> dmsDocumentIds);
}
