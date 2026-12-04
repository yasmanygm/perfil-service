#!/usr/bin/env python3
"""Compilación manual de perfil-service (sin demonios de Gradle).

En este entorno los procesos demonio/worker de Gradle no logran comunicarse
entre sí, así que la compilación se hace con javac directamente:

1. Gradle solo resuelve las dependencias e imprime los classpaths
   (la resolución sí funciona; lo que falla es el worker de compilación).
2. javac compila el código principal y las pruebas.
3. Las pruebas se ejecutan con el lanzador de consola de JUnit.
4. El JAR ejecutable se empaqueta a mano con el layout de Spring Boot
   (BOOT-INF/classes + BOOT-INF/lib + loader), igual que hace bootJar.
"""
import os
import re
import shutil
import subprocess
import sys
import zipfile
import xml.etree.ElementTree as ET
from datetime import datetime, timezone

BASE = os.path.expanduser("~/android-tools")
PROJ = os.path.expanduser("~/workspace/perfil-service")
sys.path.insert(0, BASE)
import prefetch  # noqa: E402

JAVA_HOME = f"{BASE}/jdk"
JAVAC = f"{JAVA_HOME}/bin/javac"
JAVA = f"{JAVA_HOME}/bin/java"
ENV = dict(os.environ, JAVA_HOME=JAVA_HOME, GRADLE_OPTS="-Xmx1536m -Dfile.encoding=UTF-8")
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
LOCAL = prefetch.LOCAL

_fetched = set()


def pom_path(g, a, v):
    return os.path.join(LOCAL, g.replace(".", "/"), a, v, f"{a}-{v}.pom")


def resolve_prop(value, props):
    value = value or ""
    for _ in range(6):
        m = re.search(r"\$\{([^}]+)\}", value)
        if not m:
            break
        value = value.replace(m.group(0), props.get(m.group(1), m.group(0)))
    return value


def fetch_with_family(gav):
    g, a, v = gav.split(":")
    if gav in _fetched:
        return {}
    _fetched.add(gav)
    prefetch.get_artifact(gav)
    p = pom_path(g, a, v)
    if not os.path.exists(p):
        return {}
    try:
        root = ET.parse(p).getroot()
    except Exception:
        return {}
    props = {}
    props_el = root.find("m:properties", NS)
    if props_el is not None:
        for child in props_el:
            props[child.tag.split("}")[-1]] = (child.text or "").strip()
    props.setdefault("project.version", v)
    props.setdefault("pom.version", v)
    parent = root.find("m:parent", NS)
    if parent is not None:
        pg = (parent.findtext("m:groupId", "", NS) or "").strip()
        pa = (parent.findtext("m:artifactId", "", NS) or "").strip()
        pv = resolve_prop((parent.findtext("m:version", "", NS) or "").strip(), props)
        if pg and pa and pv and "${" not in pv:
            merged = dict(fetch_with_family(f"{pg}:{pa}:{pv}"))
            merged.update(props)
            props = merged
    dm = root.find("m:dependencyManagement/m:dependencies", NS)
    if dm is not None:
        for dep in dm.findall("m:dependency", NS):
            if (dep.findtext("m:scope", "", NS) or "").strip() != "import":
                continue
            dg = (dep.findtext("m:groupId", "", NS) or "").strip()
            da = (dep.findtext("m:artifactId", "", NS) or "").strip()
            dv = resolve_prop((dep.findtext("m:version", "", NS) or "").strip(), props)
            if dg and da and dv and "${" not in dv:
                fetch_with_family(f"{dg}:{da}:{dv}")
    return props


PATTERNS = [
    re.compile(r"Could not resolve ([a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.+\-]+)"),
    re.compile(r"No cached version of ([a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.+\-]+)"),
    re.compile(r"Could not find ([a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.+\-]+)\."),
]
PATTERN_SIN_VERSION = re.compile(r"No cached version of ([a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.\-]+): available")
VERSIONES_BOM = {
    "org.springframework.boot": "3.3.5",
    "org.junit.platform": "1.10.5",
    "org.junit.jupiter": "5.10.5",
    "org.junit.vintage": "5.10.5",
    "org.mockito": "5.11.0",
}


def run(cmd, cwd=PROJ, check=True):
    print("+ " + " ".join(cmd), flush=True)
    r = subprocess.run(cmd, cwd=cwd, env=ENV, capture_output=True, text=True)
    if r.stdout:
        print(r.stdout[-3000:], flush=True)
    if r.stderr:
        print(r.stderr[-3000:], flush=True)
    if check and r.returncode != 0:
        print(f"FALLO (exit {r.returncode})", flush=True)
        sys.exit(1)
    return r


def resolve_classpaths():
    seen = set()
    for round_no in range(1, 31):
        print(f"===== RESOLUCIÓN RONDA {round_no} =====", flush=True)
        r = subprocess.run(
            [f"{BASE}/gradle-8.9/bin/gradle", "--no-daemon", "--offline",
             "--refresh-dependencies", "--max-workers=1",
             "--init-script", f"{BASE}/offline-init.gradle",
             "-I", f"{PROJ}/print-cp.gradle",
             "printClasspaths", "--console=plain"],
            cwd=PROJ, env=ENV, capture_output=True, text=True,
        )
        out = r.stdout + r.stderr
        if r.returncode == 0 and os.path.exists(f"{PROJ}/classpaths.txt"):
            print("classpaths resueltos", flush=True)
            return
        missing = set()
        for pat in PATTERNS:
            missing.update(m.rstrip(".") for m in pat.findall(out))
        for ga in PATTERN_SIN_VERSION.findall(out):
            version = VERSIONES_BOM.get(ga.split(":")[0])
            if version:
                missing.add(f"{ga}:{version}")
        missing -= seen
        if not missing:
            print("resolución falló sin artefactos nuevos:", flush=True)
            print("\n".join(out.splitlines()[-40:]), flush=True)
            sys.exit(1)
        print(f"faltan {len(missing)} artefactos; descargando…", flush=True)
        for gav in sorted(missing):
            seen.add(gav)
            fetch_with_family(gav)
            print(f"  descargado {gav}", flush=True)
    print("se agotaron las rondas de resolución", flush=True)
    sys.exit(1)


def parse_classpaths():
    cps = {}
    current = None
    with open(f"{PROJ}/classpaths.txt") as f:
        for line in f:
            line = line.strip()
            if line.startswith("== "):
                current = line.strip("= ").strip()
                cps[current] = []
            elif line and current:
                cps[current].append(line)
    return cps


def find_sources(root):
    out = []
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if name.endswith(".java"):
                out.append(os.path.join(dirpath, name))
    return sorted(out)


def leer_version():
    """La versión vive en build.gradle: de ahí salen el nombre del JAR, el
    manifiesto y build-info.properties (lo mismo que hace Gradle)."""
    with open(f"{PROJ}/build.gradle", encoding="utf-8") as f:
        m = re.search(r"^\s*version\s*=\s*'([^']+)'", f.read(), re.M)
    if not m:
        print("no se encontró la versión en build.gradle", flush=True)
        sys.exit(1)
    return m.group(1)


def escribir_build_info(classes_dir, version):
    """META-INF/build-info.properties, igual que la tarea buildInfo de Gradle."""
    meta_inf = os.path.join(classes_dir, "META-INF")
    os.makedirs(meta_inf, exist_ok=True)
    ahora = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.000Z")
    with open(os.path.join(meta_inf, "build-info.properties"), "w", encoding="utf-8") as f:
        f.write("build.artifact=perfil-service\n")
        f.write("build.group=cu.datys\n")
        f.write("build.name=perfil-service\n")
        f.write(f"build.time={ahora}\n")
        f.write(f"build.version={version}\n")


def main():
    version = leer_version()
    print(f"===== VERSIÓN {version} =====", flush=True)
    resolve_classpaths()
    cps = parse_classpaths()
    for name, files in cps.items():
        print(f"{name}: {len(files)} ficheros", flush=True)

    classes_dir = f"{PROJ}/build/manual/classes"
    test_classes_dir = f"{PROJ}/build/manual/test-classes"
    shutil.rmtree(f"{PROJ}/build/manual", ignore_errors=True)
    os.makedirs(classes_dir, exist_ok=True)
    os.makedirs(test_classes_dir, exist_ok=True)

    print("===== COMPILANDO CÓDIGO PRINCIPAL =====", flush=True)
    main_sources = find_sources(f"{PROJ}/src/main/java")
    run([JAVAC, "-encoding", "UTF-8", "--release", "17", "-parameters",
         "-cp", ":".join(cps["compileClasspath"]),
         "-d", classes_dir] + main_sources)
    shutil.copytree(f"{PROJ}/src/main/resources", classes_dir, dirs_exist_ok=True)
    escribir_build_info(classes_dir, version)

    print("===== COMPILANDO PRUEBAS =====", flush=True)
    test_sources = find_sources(f"{PROJ}/src/test/java")
    test_cp = ":".join([classes_dir] + cps["testCompileClasspath"])
    run([JAVAC, "-encoding", "UTF-8", "--release", "17", "-parameters",
         "-cp", test_cp, "-d", test_classes_dir] + test_sources)

    print("===== EJECUTANDO PRUEBAS =====", flush=True)
    junit_console = "/tmp/junit-platform-console-standalone-1.10.5.jar"
    if not os.path.exists(junit_console):
        run(["curl", "-sfL", "--max-time", "120", "-o", junit_console,
             "https://repo.maven.apache.org/maven2/org/junit/platform/"
             "junit-platform-console-standalone/1.10.5/junit-platform-console-standalone-1.10.5.jar"],
            cwd="/tmp")
    test_runtime_cp = ":".join([classes_dir, test_classes_dir] + cps["testRuntimeClasspath"])
    r = run([JAVA, "-jar", junit_console, "execute",
             "--class-path", test_runtime_cp,
             "--select-class", "cu.datys.perfil.cliente.controller.ServicioControllerTest",
             "--select-class", "cu.datys.perfil.cliente.ServicioApiClientTest",
             "--select-class", "cu.datys.perfil.cliente.config.ApiPropertiesTest",
             "--select-class", "cu.datys.perfil.cliente.config.TlsSupportTest",
             "--select-class", "cu.datys.perfil.cliente.service.PerfilServiceTest",
             "--details=tree"], check=False)
    if r.returncode != 0:
        print("LAS PRUEBAS FALLARON", flush=True)
        sys.exit(1)
    print("PRUEBAS OK", flush=True)

    print("===== EMPAQUETANDO JAR EJECUTABLE =====", flush=True)
    fetch_with_family("org.springframework.boot:spring-boot-loader:3.3.5")
    loader_jar = os.path.join(
        LOCAL, "org/springframework/boot/spring-boot-loader/3.3.5/spring-boot-loader-3.3.5.jar")
    if not os.path.exists(loader_jar):
        print("no se encontró spring-boot-loader", flush=True)
        sys.exit(1)

    libs_dir = f"{PROJ}/build/libs"
    os.makedirs(libs_dir, exist_ok=True)
    jar_path = f"{libs_dir}/perfil-service-{version}.jar"
    manifest = (
        "Manifest-Version: 1.0\r\n"
        "Main-Class: org.springframework.boot.loader.launch.JarLauncher\r\n"
        "Start-Class: cu.datys.perfil.cliente.PerfilServiceApplication\r\n"
        "Spring-Boot-Version: 3.3.5\r\n"
        "Spring-Boot-Classes: BOOT-INF/classes/\r\n"
        "Spring-Boot-Lib: BOOT-INF/lib/\r\n"
        "Implementation-Title: perfil-service\r\n"
        f"Implementation-Version: {version}\r\n"
        "\r\n"
    )
    with zipfile.ZipFile(jar_path, "w") as z:
        z.writestr("META-INF/MANIFEST.MF", manifest, compress_type=zipfile.ZIP_STORED)
        with zipfile.ZipFile(loader_jar) as loader:
            for item in loader.infolist():
                if item.filename.startswith("META-INF/"):
                    continue
                z.writestr(item.filename, loader.read(item.filename),
                           compress_type=zipfile.ZIP_STORED)
        # Entradas de directorio explícitas: el loader de Spring Boot las
        # necesita para localizar BOOT-INF/classes y BOOT-INF/lib.
        dirs = {"BOOT-INF/", "BOOT-INF/classes/", "BOOT-INF/lib/"}
        for dirpath, _dirs, _files in os.walk(classes_dir):
            rel = os.path.relpath(dirpath, classes_dir)
            if rel != ".":
                dirs.add("BOOT-INF/classes/" + rel.replace(os.sep, "/") + "/")
        for d in sorted(dirs):
            z.writestr(d, "", compress_type=zipfile.ZIP_STORED)
        for dirpath, _dirs, files in os.walk(classes_dir):
            for name in files:
                full = os.path.join(dirpath, name)
                arc = "BOOT-INF/classes/" + os.path.relpath(full, classes_dir)
                z.write(full, arc, compress_type=zipfile.ZIP_DEFLATED)
        for jar in cps["runtimeClasspath"]:
            z.write(jar, "BOOT-INF/lib/" + os.path.basename(jar),
                    compress_type=zipfile.ZIP_STORED)
    size_mb = os.path.getsize(jar_path) / (1024 * 1024)
    print(f"JAR LISTO: {jar_path} ({size_mb:.1f} MB)", flush=True)


if __name__ == "__main__":
    main()
