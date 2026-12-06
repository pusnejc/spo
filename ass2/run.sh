#!/bin/sh
DIR="$(cd "$(dirname "$0")" && pwd)"
javac -d "$DIR/out" "$DIR"/*.java && java -cp "$DIR/out" ass2.Main "$@"
