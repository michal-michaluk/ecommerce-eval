# Static binary on an empty base: no distro, no shell, nothing to patch.
# The config is not baked in — it carries the database password, so it is mounted from a Secret at
# /etc/pgoutbox/config.yaml (see scripts/pgoutbox.sh). Built from cli/pgoutbox/build as the context.
FROM scratch
COPY pgoutbox /pgoutbox
ENTRYPOINT ["/pgoutbox"]
CMD ["-config", "/etc/pgoutbox/config.yaml"]
