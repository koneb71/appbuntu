# Builder for appbuntu guest images. arm64 only; runs with --privileged so the rootfs can be chrooted into.
ARG BUILDER_IMAGE=ubuntu:24.04
FROM ${BUILDER_IMAGE}
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends \
      ca-certificates curl gnupg xz-utils zstd tar jq python3 file \
      dpkg-dev binutils fakeroot e2fsprogs dosfstools qemu-utils procps \
    && rm -rf /var/lib/apt/lists/*
COPY entrypoint.sh /entrypoint.sh
RUN chmod +x /entrypoint.sh
WORKDIR /work
ENTRYPOINT ["/entrypoint.sh"]
