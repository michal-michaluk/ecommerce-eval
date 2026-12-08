# Static binary on an empty base: no distro, no shell, nothing to patch.
FROM scratch
COPY outbox-relay /outbox-relay
ENTRYPOINT ["/outbox-relay"]
CMD ["serve"]
