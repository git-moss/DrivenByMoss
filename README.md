# DrivenByMoss
Bitwig Studio extensions to support several controllers

### Building and Installing the extension

Users should download and install the version from the
[main site](http://www.mossgrabers.de/Software/Bitwig/Bitwig.html).
These directions are for developers to test changes prior to release.

1. Install Maven and dependences, either [from here](https://maven.apache.org/install.html)
or if on Linux, using the distro package manager, e.g. `yum install maven` or
`apt-get install maven`.
2. Run `mvn install` in this repo's root. There are some helper batch files for each supported operating system to simplify this: release-windows.cmd, release-macos.sh and release-linux.sh. Make sure that the Java JDK / environment variable used in the batch file is configured correctly.
3. Follow [installation instructions] in the included manual for further steps.
