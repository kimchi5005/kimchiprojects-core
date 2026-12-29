#!/bin/sh
# PRE_START_SCRIPT for itzg/minecraft-server.
# If the plugin wrote the reset flag, delete the resource dimension
# folder so a fresh world is generated on this startup.
FLAG="/data/plugins/KimchiProjectsCore/shigen-reset-pending"
DIM="/data/world/dimensions/minecraft/shigen"
if [ -f "$FLAG" ]; then
  echo "[shigen-reset] Reset flag found, deleting $DIM"
  rm -rf "$DIM"
  rm -f "$FLAG"
fi
