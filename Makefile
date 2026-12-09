# Guest image pipeline. Everything runs inside the builder container (images/builder/Dockerfile) so the result
# is the same on a Mac (OrbStack/Docker Desktop, native arm64) and on ubuntu-24.04-arm GitHub runners.
.PHONY: proot test-proot test-proot-desktop avf all builder latest-json sign publish clean

PROOT_TARBALL = images/out/appbuntu-proot-ubuntu-24.04-arm64.tar.zst
IMAGE_VERSION ?= dev

all: proot

builder:
	images/scripts/docker-run.sh --build-only

proot:
	IMAGE_VERSION=$(IMAGE_VERSION) images/scripts/docker-run.sh proot

test-proot:
	images/proot/test/docker-proot-test.sh $(PROOT_TARBALL)

test-proot-desktop:
	images/proot/test/docker-proot-test.sh $(PROOT_TARBALL) --desktop

avf:
	@echo "avf image: not implemented yet (milestone M4)"; exit 1

# Release steps (see keys/README.md). latest-json -> sign -> publish, in that order.
latest-json:
	tools/release/make-latest-json.py images/out --version $(IMAGE_VERSION) $(if $(BASE_URL),--base-url $(BASE_URL))

sign:
	IMAGE_VERSION=$(IMAGE_VERSION) images/scripts/sign.sh images/out

publish:
	images/scripts/publish.sh images-v$(IMAGE_VERSION) images/out

clean:
	rm -rf images/out
	docker volume rm appbuntu-cache 2>/dev/null || true
