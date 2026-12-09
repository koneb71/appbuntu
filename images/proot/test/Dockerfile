# Test image for `make test-proot`: Ubuntu arm64 plus the same Termux proot fork the app ships, built for glibc.
# Ubuntu's packaged proot lacks --kill-on-exit/--link2symlink and crashes under some hypervisors, so we build our own.
ARG BUILDER_IMAGE=ubuntu:24.04
FROM ${BUILDER_IMAGE}
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends \
      build-essential gawk libtalloc-dev zstd curl ca-certificates procps file \
    && rm -rf /var/lib/apt/lists/*
COPY src /tmp/proot/src
RUN cd /tmp/proot/src && make clean >/dev/null 2>&1 || true \
    && CPPFLAGS='-DARG_MAX=131072 -DVERSION=\"5.1.107.104-appbuntu-test\"' PROOT_UNBUNDLE_LOADER=/__set_PROOT_LOADER__ \
       make -f GNUmakefile -j4 V=0 GIT=false HAS_LOADER_32BIT= proot loader/loader \
    && install -m755 proot /usr/local/bin/proot && install -m755 loader/loader /usr/local/bin/proot-loader \
    && rm -rf /tmp/proot
ENV PROOT_LOADER=/usr/local/bin/proot-loader
RUN useradd -m -u 10200 app
