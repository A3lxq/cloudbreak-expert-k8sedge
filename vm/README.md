# VM / OVA -- K8s Edge

Guest OS: **Ubuntu Server 24.04 LTS** (official cloud image), via
QEMU/KVM + cloud-init (NoCloud). **Kubernetes-in-VM** -- this box's
whole point is a real Kubernetes RBAC-abuse chain, which has no
Docker-backend equivalent at all. This VM runs a real, single-node
[k3s](https://k3s.io/) cluster inside the guest as the deliberately-
vulnerable target, installed by `remote-provision.sh` (not cloud-init
-- it needs to run after Docker is up, since the app image is built
with `docker build` and imported straight into k3s's own containerd
store, no registry involved at all). Docker is this box's
IMAGE-BUILD tool only; k3s's own containerd is what actually runs the
pod. This is the first box in the series to need a real Kubernetes
control plane rather than just Docker Compose -- see "Design notes"
below for why a few things had to be done by hand that an orchestrator
would otherwise automate.

## Design notes

- **Everything runs in the `default` namespace.** The real orchestrator
  (`ctf-orchestrator/orchestrator/backends/k8s_backend.py`) gives each
  team its own namespace for isolation; this VM only ever has one
  player, so there's nothing to isolate and no reason to replicate
  that complexity.
- **The Secret + narrow Role/RoleBinding are created by hand**, in
  `remote-provision.sh`, as the *exact same shape* the orchestrator's
  own `_create_mounted_secret_rbac` creates for a real per-team
  deployment: one Secret holding flag 6's value, a Role granting `get`
  on that one named Secret, and a RoleBinding handing it to the
  namespace's own `default` ServiceAccount -- the one every Pod
  auto-mounts unless it opts out.
- **The app's image is never pushed to a registry.** `docker build`
  produces it locally, then `docker save <image> | sudo k3s ctr images
  import -` hands it straight to k3s's own containerd, with the
  Deployment's `imagePullPolicy: Never` so kubelet doesn't try (and
  fail) to pull it from Docker Hub.
- **The Service is a NodePort, fixed at 30500**, matching this box's
  own published front door -- `boot-vm.sh` forwards the VM's host port
  5080 straight to it (not the box's own original 5000 -- that host
  port was already bound by something else on the build host).

Flags are **static**, baked in once at provisioning time from a fixed
release secret (not a per-deployment secret like the orchestrator's
own per-team build uses) -- every copy of the exported OVA has the
same flags. The release secret itself is never committed;
`organizer/release-secret.txt` (gitignored) holds it, and
`organizer/verify.py` uses it to check submissions.

`verify.sh` drives the real exploit chain end-to-end: a genuine Java
deserialization RCE (`vm/scripts/Serialize.java`, compiled together
with the box's own real `SyncTask.java` to build a byte-for-byte-
correct serialized gadget, not a guessed wire format) proves command
execution, reads this box's own local proof files, then reads the
pod's own auto-mounted ServiceAccount token and uses it -- with a
plain `curl` call, genuinely present in the app's own minimal runtime
image -- against the real in-VM Kubernetes API to fetch the one Secret
its narrow RBAC grant allows (confirming a blanket `list` over every
Secret in the namespace is correctly denied first). That Secret's own
value doubles as the hidden admin console's Basic-Auth password.

## Layout

```
vm/
    images/            base cloud image (downloaded, gitignored, large)
    cloud-init/        user-data.yaml, meta-data.yaml, network-config.yaml
                       (committed -- this IS the reproducible setup;
                       installs docker.io, curl, openssl, and a JDK --
                       the JDK is for verify.sh's own Serialize.java
                       helper, not for the app's own minimal JRE image)
    seed/              generated cloud-init seed.img (gitignored)
    disks/             the VM's writable qcow2 disk (gitignored, large)
    keys/              build-only SSH keypair (gitignored -- never shared
                       with players; regenerate your own if rebuilding)
    docker-stack/      the app's own real Docker build context
                       (Dockerfile, App.java, SyncTask.java, entrypoint.sh)
                       -- committed as real files, not an embedded blob.
    scripts/
        create-disk.sh         build the disk + seed from the base image
        boot-vm.sh             start the VM (forwards the app's NodePort)
        stop-vm.sh             clean shutdown
        provision.sh           (host) copies docker-stack/ onto the guest,
                               then runs remote-provision.sh over SSH
        remote-provision.sh    (runs inside the VM) installs k3s, builds +
                               imports the app image, applies the real k8s
                               manifests (Secret/Role/RoleBinding/
                               Deployment/Service). NOT confirmed safely
                               re-runnable -- rebuild the disk from
                               scratch (create-disk.sh --force) to retry.
        Serialize.java          builds a real serialized SyncTask gadget,
                               compiled fresh by verify.sh against the
                               box's own actual SyncTask.java source
        verify.sh               proves all 10 flags work end-to-end, incl.
                               the real deserialization RCE and the real
                               Kubernetes API access via the stolen token
        export-vm.sh            snapshot + flatten to a standalone qcow2
        export-ova.sh            package that into a standard OVA
```

There is no single `box.sh` here (same as the other Kubernetes-in-VM
and Docker-in-VM boxes) -- build through the individual steps below,
since k3s's own install + the image build are each worth watching run
on their own.

## Build from source

```
cd vm
# put ubuntu-24.04-server-cloudimg-amd64.img in images/ first
# put your own ed25519 keypair in keys/ctfbuilder_ed25519[.pub],
# and reference the .pub in cloud-init/user-data.yaml
# generate a release secret: openssl rand -hex 32 > ../organizer/release-secret.txt
./scripts/create-disk.sh
./scripts/boot-vm.sh      # wait a few minutes for first boot + cloud-init
./scripts/provision.sh    # installs k3s, builds + imports the image, applies manifests
./scripts/verify.sh       # proves all 10 flags before you export anything
./scripts/export-vm.sh
./scripts/export-ova.sh
```

Before committing or uploading, run `../scripts/check-flag-leak.sh`
from the repo root to confirm no real flag value ever landed in the
tracked source tree.

## Using the pre-built OVA

Download the `.ova` from this repo's Releases page, then File > Import
Appliance in VirtualBox (or Open in VMware Workstation/Fusion). Power
it on and wait a few minutes -- installing k3s and building/starting
the app happens automatically on first boot and can take a while
depending on your hardware. Once up, the app is reachable on the VM's
forwarded port 5080 (NAT adapter -- check your hypervisor's own
port-forwarding rules for the actual mapped port). There is no
player-facing SSH foothold on this box at all -- every step past the
initial RCE happens entirely in-cluster, the same way a real attacker
pivots after landing RCE inside a pod.

**This is an intentionally vulnerable machine, and it runs a real
Kubernetes cluster as its own target. Import it only on an isolated
network/host.**
