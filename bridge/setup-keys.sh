#!/usr/bin/env bash
set -euo pipefail
umask 077
state="${AGENT_ISLAND_STATE:-$HOME/.local/share/agent-island-community}"
mkdir -p "$state"
cd "$state"
if [[ ! -e feed.key && ! -e feed.crt ]]; then
  openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 1825 \
    -subj /CN=agent-island.invalid -addext subjectAltName=DNS:agent-island.invalid \
    -keyout feed.key -out feed.crt
fi
if [[ ! -s feed.key || ! -s feed.crt ]]; then
  echo 'Incomplete identity. Restore the certificate and key before continuing.' >&2
  exit 1
fi
if [[ ! -e pair.token ]]; then openssl rand -hex 32 > pair.token; fi
