# Building FlightGear on Ubuntu 24.04

FlightGear requires a **matching SimGear revision** and the FlightGear-specific OpenSceneGraph fork. A SimGear checkout that merely reports the same `2024.2.0` version can still be too new: its API may have changed since this FlightGear source snapshot. That mismatch causes compile errors in tools such as `fgelev` and `fgviewer`.

The commands below were verified with this repository snapshot (`807e406dd3bceca816942490a999970e157dbcfa`), SimGear commit `abe3e7c96e08fe1a28941af923e450f566620ab6`, and OpenSceneGraph fork commit `9090931c7753db996744d5d94dc00c9928a1d509`. Use corresponding revisions if building a different FlightGear checkout.

## Install build dependencies

```bash
sudo apt update
sudo apt install -y \
  build-essential cmake ninja-build pkg-config git \
  libboost-all-dev libopenscenegraph-dev \
  libopenal-dev libalut-dev libgl1-mesa-dev libglu1-mesa-dev \
  libx11-dev libxext-dev libxi-dev libxmu-dev libxrandr-dev \
  libudev-dev libdbus-1-dev libevent-dev \
  libcurl4-openssl-dev libsqlite3-dev liblzma-dev zlib1g-dev \
  libpng-dev libjpeg-dev libtiff-dev libfreetype6-dev \
  libpulse-dev libasound2-dev \
  qt6-base-dev qt6-declarative-dev qt6-svg-dev qt6-tools-dev qt6-tools-dev-tools \
  libspeex-dev libspeexdsp-dev libgsm1-dev libsndfile1-dev \
  nlohmann-json3-dev libpango1.0-dev \
  libavcodec-dev libavformat-dev libavutil-dev libswscale-dev libc-ares-dev
```

## Build the FlightGear OpenSceneGraph fork

```bash
git clone https://gitlab.com/flightgear/openscenegraph.git fg-osg
cd fg-osg
git checkout 9090931c7753db996744d5d94dc00c9928a1d509
cmake -S . -B ../osgbuild -G Ninja \
  -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_INSTALL_PREFIX="$HOME/fgdeps" \
  -DBUILD_OSG_PLUGINS=ON
cmake --build ../osgbuild --parallel 4
cmake --install ../osgbuild
cd ..
```

## Build the matching SimGear

```bash
git clone https://gitlab.com/flightgear/simgear.git simgear
git -C simgear checkout abe3e7c96e08fe1a28941af923e450f566620ab6
cmake -S simgear -B sgbuild -G Ninja \
  -DCMAKE_BUILD_TYPE=RelWithDebInfo \
  -DCMAKE_INSTALL_PREFIX="$HOME/fgdeps" \
  -DCMAKE_PREFIX_PATH="$HOME/fgdeps" \
  -DCMAKE_INCLUDE_PATH="$HOME/fgdeps/include" \
  -DCMAKE_LIBRARY_PATH="$HOME/fgdeps/lib" \
  -DOSG_INCLUDE_DIR="$HOME/fgdeps/include" \
  -DOSG_LIBRARY="$HOME/fgdeps/lib/libosg.so"
cmake --build sgbuild --parallel 4
cmake --install sgbuild
```

## Configure and build FlightGear

From the FlightGear source root:

```bash
cmake -S . -B fgbuild -G Ninja \
  -DCMAKE_BUILD_TYPE=RelWithDebInfo \
  -DCMAKE_PREFIX_PATH="$HOME/fgdeps" \
  -DCMAKE_LIBRARY_PATH="$HOME/fgdeps/lib" \
  -DCMAKE_MODULE_PATH="$PWD/simgear/CMakeModules" \
  -DOSG_INCLUDE_DIR="$HOME/fgdeps/include" \
  -DOSG_LIBRARY="$HOME/fgdeps/lib/libosg.so" \
  -DOSG_LIBRARY_RELEASE="$HOME/fgdeps/lib/libosg.so" \
  -DSimGear_DIR="$HOME/fgdeps/lib/cmake/SimGear"
cmake --build fgbuild --parallel 4
```

The full build also produces helper programs and utilities. To build only the main simulator executable, use `cmake --build fgbuild --target fgfs --parallel 4`.

This builds the program, but running it also requires the matching `fgdata` aircraft, scenery, and configuration files. Set `FG_DATA_DIR` to a completed fgdata checkout or pass the data path when launching the simulator. A headless build environment can compile and link FlightGear, but cannot validate interactive graphics or flight behavior.
