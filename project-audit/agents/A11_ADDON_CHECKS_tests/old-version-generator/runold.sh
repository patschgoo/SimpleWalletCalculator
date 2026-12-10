#!/bin/bash
n=$1
cd /tmp/A11-old-$n && timeout 580 /opt/gradle/bin/gradle --no-daemon -q -I /tmp/coretest/init.gradle -PcoreOnly=true :core:test --tests app.simplewallet.core.A11GenTest > /tmp/A11-gen/old$n.log 2>&1
echo "v$n exit $?" >> /tmp/A11-gen/old$n.log
