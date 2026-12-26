package com.pico.calcvault;

interface IShellHideService {
    void destroy() = 16777114;
    String ping() = 1;
    String hidePackage(String packageName) = 2;
    String unhidePackage(String packageName) = 3;
    String forceStopPackage(String packageName) = 4;
    boolean isPackageResumed(String packageName) = 5;
}
