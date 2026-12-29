#!/bin/sh
# PRE_START_SCRIPT for itzg/minecraft-server.
# If the plugin wrote the reset flag, delete the resource dimension
# folder so a fresh world is generated on this startup.
FLAG="/data/plugins/KimchiProjectsCore/shigen-reset-pending"
DIMS="/data/world/dimensions/minecraft/shigen /data/world/dimensions/minecraft/shigen_nether /data/world/dimensions/minecraft/shigen_end"
if [ -f "$FLAG" ]; then
  for DIM in $DIMS; do
    echo "[shigen-reset] Reset flag found, deleting $DIM"
    rm -rf "$DIM"
  done
  # Randomize dimension seeds so the regenerated resource worlds
  # are different every reset (otherwise the world seed repeats).
  for JSON in /data/world/datapacks/shigen/data/minecraft/dimension/shigen.json \
              /data/world/datapacks/shigen/data/minecraft/dimension/shigen_nether.json \
              /data/world/datapacks/shigen/data/minecraft/dimension/shigen_end.json; do
    if [ -f "$JSON" ]; then
      SEED=$(( $(date +%s) * 1000003 + $$ ))
      sed -i "s/\"seed\": *[0-9]*/\"seed\": $SEED/" "$JSON"
      echo "[shigen-reset] New seed for $JSON: $SEED"
    fi
  done
  rm -f "$FLAG"
fi
