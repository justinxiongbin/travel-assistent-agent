#!/bin/bash

args=("--spring.profiles.active=${PROFILE:-prod}")
[[ -n "$NACOS_SERVER_ADDR" ]] && args+=("--spring.cloud.nacos.server-addr=$NACOS_SERVER_ADDR")
[[ -n "$NACOS_DISCOVERY_NAMESPACE" ]] && args+=("--spring.cloud.nacos.discovery.namespace=$NACOS_DISCOVERY_NAMESPACE")
[[ -n "$NACOS_CONFIG_NAMESPACE" ]] && args+=("--spring.cloud.nacos.config.namespace=$NACOS_CONFIG_NAMESPACE")
[[ -n "$SENTINEL_CLIENT_HOST" ]] && args+=("--spring.cloud.sentinel.transport.clientIp=$SENTINEL_CLIENT_HOST")

exec java -server -Ddefault.client.encoding=UTF-8 -Dfile.encoding=UTF-8 \
    ${JAVA_OPT} ${JAVA_OPTS} -jar /travel-assistant-backend.jar "${args[@]}" "$@"
