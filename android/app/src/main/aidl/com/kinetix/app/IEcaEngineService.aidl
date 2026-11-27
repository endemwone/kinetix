package com.kinetix.app;

interface IEcaEngineService {
    boolean isEngineRunning();
    void syncReceivers();
    void dispatchEvent(String triggerType, String workflowId);
    void runWorkflowNow(String workflowId);
    double getEngineHeapMb();
    int getEnginePid();
}
