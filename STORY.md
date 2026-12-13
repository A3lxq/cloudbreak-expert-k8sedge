# Ticket 5: K8s Edge

The admin API from Ticket 4 is one tenant of something bigger: the
Kubernetes cluster Nimbus migrated everything onto. Ticket 5 is where
Dana's queue stops being about one box and starts being about the
cluster itself.

A sync service on this app has its own insecure-deserialization bug
— real application code, not a borrowed library gadget chain. Landing
code execution through it hands over the pod's own auto-mounted
identity, which the cluster's own API will honor: a narrowly-scoped
permission grant that's just wide enough to read one Secret. That
Secret doubles as the password to an admin console nobody else knows
exists.

Dana's note, written in a hurry: "This isn't a web bug anymore. This
is the cluster talking to itself and nobody listening." Ticket 6
pulls every mechanic Nimbus has ever reused into one place.
