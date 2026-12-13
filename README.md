# Cloudbreak Pipeline -- K8s Edge

![banner](banner.jpeg)

**Difficulty: Expert tier.** The fifth box of **Cloudbreak Pipeline**,
a new 8-tier red-team game -- a separate ladder from
[The Halcyon Protocol](https://github.com/A3lxq?tab=repositories&q=synnefo-)
series, telling one escalating cloud-native/DevOps-flavored red-team
engagement against the fictional "Nimbus Freight" logistics startup.

This box: a real Java insecure deserialization RCE -- the app's own
`SyncTask` class, not a brittle third-party gadget chain
(commons-collections etc.). Real-world Java deserialization bugs are
just as often in application code as in a well-known library's; this
is a faithful, not a weakened, stand-in. The app's own verbose error
handling reveals the vulnerable class and field names directly, the
same hint a real player needs to reconstruct a working gadget with no
access to this box's own source.

The RCE is used to steal the pod's own auto-mounted default
ServiceAccount token, used against the real Kubernetes API to read a
Secret a narrowly-scoped RBAC grant exposes. That Secret's own value
doubles as the password for a hidden admin console on the same app.
10 real flags, no decoys.

**Kubernetes-only** -- there's no equivalent capability on a Docker
backend at all, since the whole point is attacking a real Kubernetes
API server.

> "This isn't a web bug anymore. This is the cluster talking to
> itself and nobody listening." — Dana Okafor's note on Ticket 5; see
> [`STORY.md`](STORY.md) for the full case file.

## Running it

This box is built and provisioned per-team by
[ctf-orchestrator](https://github.com/A3lxq/CTF-orchestrator)
(Kubernetes backend only) -- this repo holds the box's own source
(`docker/Dockerfile`, `docker/app/src/`, the per-team `CTF_SECRET`/HMAC
flag scheme) which the orchestrator pulls in as a git submodule under
its own `boxes-src/cloudbreak-expert-k8sedge/`.

To build it standalone for testing:
```bash
cd docker
docker build -t ctf-boxes/cloudbreak-expert-k8sedge:latest .
docker run -d -e CTF_SECRET=<any-string> -p 5000:5000 \
    ctf-boxes/cloudbreak-expert-k8sedge:latest
```

Note that flags 1-5 (recon, the deserialization RCE itself) work
standalone this way, but flags 6 onward need the real Kubernetes
RBAC grant (`k8s_secret_exposure` in the box's own spec in
ctf-orchestrator) that only exists once this box is actually
provisioned by the orchestrator's Kubernetes backend.

## More

- [`STORY.md`](STORY.md) — the in-universe case file
