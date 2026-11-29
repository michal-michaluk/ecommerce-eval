# k3s modes — install and operation

`run-apps` drives two different k3s layouts. Pick one with `--k3s`:

| mode | cluster | when |
| --- | --- | --- |
| `native` | the host's **own k3s binary** as a plain root process (`/usr/local/bin/k3s`) | inside the microsandbox image, and anywhere k3s is installed natively |
| `container` | k3s inside a **privileged podman container** (`rancher/k3s`) — k3d-shaped | macOS + podman machine, no native k3s |
| `auto` (default) | `native` when `/usr/local/bin/k3s-cluster-import` exists, else `container` | day-to-day |

## Why a native mode exists

A k3s **container** needs kernel privileges that a rootless podman inside the
sandbox cannot grant. Measured inside `agent-pi` (`Dockerfile.pi`), every flag
combination failed one layer deeper:

| what k3s/kubelet must do | rootless container result |
| --- | --- |
| create `/sys/fs/cgroup/k8s.io` | `mkdir: permission denied` — PID1 is `boot.sh`, there is no systemd, so no cgroup delegation |
| write `/proc/sys/vm/overcommit_memory`, `/proc/sys/kernel/panic*` | `permission denied` — rootless `--privileged` is not privileged over `/proc/sys` |
| mount overlayfs inside overlayfs | `overlayfs snapshotter cannot be enabled`; k3s therefore runs `--snapshotter=fuse-overlayfs` (the `native` fallback copies every layer: a 3 MB pull took >60 s and a 150 MB one 18 min, vs 4.6 s under fuse-overlayfs) |

Rootful podman in the guest works (proven: node Ready, coredns Running), but it
puts root-owned files in the workspace. The native binary needs none of this: it
runs as root on the guest kernel, so cgroups and `/proc/sys` are simply real.

**Rootless k3s is not possible** — k3s is a root daemon by design. The native mode
uses **narrow sudoers**: `NOPASSWD` covers three helper scripts only
(`k3s-cluster-up`, `k3s-cluster-down`, `k3s-cluster-import`), not `k3s` itself and
not podman (`Dockerfile.base`). Everything else — `kubectl`, port-forwards, image
builds, tokens — runs as the session user `ai`.

## How the sandbox image installs it

- `Dockerfile.base:144-162` downloads `k3s` (pinned, sha256-verified) to
  `/usr/local/bin/k3s`; `kubectl`, `ctr`, `crictl` are symlinks to it (k3s
  dispatches on `argv[0]`).
- The cluster is **not** started at build. `k3s-cluster-up` (root, via sudo) starts
  it on demand and writes `/etc/rancher/k3s/k3s.yaml` as `root:ai 0640`, which is
  what plain `kubectl` reads — no `KUBECONFIG`, no copying.
- Offline core: pause / coredns / local-path-provisioner tarballs ship in
  `/var/lib/rancher/k3s/agent/images/`, so the cluster and its DNS come up with no
  registry access. Workload images (postgres, kafka, keycloak, services) are pulled
  on demand or imported from a tar.
- `k3s-cluster-import` reads an OCI tar on **stdin only** and runs
  `k3s ctr -n k8s.io images import -` as root.

## Using it

```bash
# inside the sandbox, as ai
sudo -n k3s-cluster-up                      # node Ready in ~10 s
kubectl get nodes

cd /home/ai/workspace/bottega-ai-mind/eval/ecommerce
.agents/skills/run-apps/scripts/run-apps --k3s native deploy --skip-build
.agents/skills/run-apps/scripts/run-apps --k3s native status
.agents/skills/run-apps/scripts/run-apps --k3s native stop
```

`deploy --skip-build` imports `services/*/build/jib-image.tar` through
`k3s-cluster-import`; a build needs a JDK, which the sandbox does not carry, so
build the tar on a machine that has one (the tars are on the mounted workspace).

`stop` in native mode stops the guest's k3s; it never removes a podman container.

## Resource floors

| resource | value | why |
| --- | --- | --- |
| sandbox memory | **6G** (`sfx.open.yaml`) | postgres + kafka + keycloak + 3 Spring services; at 2G every pod stays Pending (measured: 1985 MiB total, 260 MiB free with infra only) |
| sandbox cpus | 4 | three JVMs booting at once |
| root overlay | **16G** (`image: {oci: ..., upper_size: "16G"}`) | the 4G default fills while importing service images (~255 MiB each) and stops the deploy on "0.2 GiB free" |

## Troubleshooting

| symptom | cause |
| --- | --- |
| every pod `Pending`, `free` shows ~260 MiB | sandbox created with 2G — recreate from `sfx.open.yaml` |
| `error: the podman machine disk has N GiB free` / deploy stops on disk | root overlay too small — `upper_size` in the image object form (a bare `-i` on the CLI wins and DROPS `upper_size`) |
| `k3s already running (pid …)` | `k3s-cluster-up` is idempotent-by-refusal; `--k3s native` treats it as success and waits for `kubectl get nodes` |
| `x509: certificate signed by unknown authority` on pulls | only in `container` mode: containerd needs the msb CA mounted (the mode adds `-v /tmp/msb-ca-bundle.crt:/etc/ssl/certs/ca-certificates.crt:ro`) |
