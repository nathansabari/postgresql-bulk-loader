#!/bin/bash
echo "=========================================="
echo "POSTGRESQL BULK LOADER - FILE LISTING"
echo "=========================================="
echo ""
echo "Documentation Files:"
ls -lh *.md *.sql 2>/dev/null
echo ""
echo "Build Files:"
ls -lh pom.xml *.sh 2>/dev/null
echo ""
echo "Compiled JAR:"
ls -lh target/*.jar 2>/dev/null
echo ""
echo "Java Source Code (9 files):"
find src -name "*.java" -exec ls -lh {} \;
echo ""
echo "Configuration Files:"
find src -name "*.properties" -o -name "*.xml" | grep -v target
echo ""
echo "=========================================="
echo "Total Lines of Java Code:"
find src -name "*.java" -exec cat {} \; | wc -l
echo "=========================================="
