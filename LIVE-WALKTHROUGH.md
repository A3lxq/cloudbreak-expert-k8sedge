# Cloudbreak Pipeline — K8s Edge — live-platform walkthrough

**Partially verified only.** This box is Kubernetes-backend-only (no
Docker-backend equivalent — the whole point is attacking a real
Kubernetes API server). This environment has a real `k3s` cluster
running on the host, but its kubeconfig at `/etc/rancher/k3s/k3s.yaml`
is root-owned (mode 600) with no passwordless sudo available to this
session, so the orchestrator's `KubernetesBackend` could not be
exercised here. Confirmed working, standalone, without Kubernetes
(per this box's own README, flags 1-5 are documented to work this
way):

```
docker run -d -e CTF_SECRET=<any-string> -p 5000:5000 ctf-boxes/cloudbreak-expert-k8sedge:latest
curl http://127.0.0.1:5000/docs    # Flag 1 -- confirmed live, 2026-12-17
```

**Not independently re-verified here** (needs real cluster access):
flags 2-5 (recon + the `SyncTask` Java insecure-deserialization RCE
itself) and flags 6-10 (stealing the pod's ServiceAccount token,
reading the RBAC-exposed Secret, using its value against a hidden
admin console) — per the box's own README and test file
(`tests/test_phase22_cloudbreak_expert_k8sedge.py::test_full_ten_flag_chain`,
kubernetes-parametrized only). The box's Docker image builds clean and
its spec loads correctly through `orchestrator.boxes.registry.BoxRegistry`.
Flag this to whoever has kubeconfig access on the real deployment host
for a full live run before this box goes live.
