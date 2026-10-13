package com.fleetsync.scheduler;

public interface ManualJob {
    String name();

    boolean runNow();
}
