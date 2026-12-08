#!/bin/sh
set -eu
service_port="${PORT:-10000}"
case "$service_port" in *[!0-9]*|'') echo 'Invalid PORT' >&2; exit 1;; esac
if [ "$service_port" -eq 8080 ]; then echo 'PORT must differ from the internal backend port 8080' >&2; exit 1; fi
sed -e "s/listen 80;/listen ${service_port};/" \
    -e 's@root /usr/share/nginx/html;@root /app/frontend;@' \
    -e 's@http://backend:8080@http://127.0.0.1:8080@' \
    /app/nginx.template > /etc/nginx/conf.d/default.conf
su -s /bin/sh app -c 'exec "$1" -XX:MaxRAMPercentage=60 -jar /app/app.jar --server.port=8080' sh "${JAVA_HOME}/bin/java" &
backend_pid=$!
trap 'kill "$backend_pid" ${nginx_pid:+"$nginx_pid"} 2>/dev/null || true' TERM INT EXIT
while ! bash -c 'echo > /dev/tcp/127.0.0.1/8080' 2>/dev/null; do
    if ! kill -0 "$backend_pid" 2>/dev/null; then
        echo 'CodeOrbit backend stopped during startup' >&2
        exit 1
    fi
    sleep 2
done
nginx -g 'daemon off;' &
nginx_pid=$!
trap 'kill "$backend_pid" "$nginx_pid" 2>/dev/null || true' TERM INT EXIT
while kill -0 "$backend_pid" 2>/dev/null && kill -0 "$nginx_pid" 2>/dev/null; do sleep 2; done
echo 'A CodeOrbit service stopped unexpectedly' >&2
exit 1
