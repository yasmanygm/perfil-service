#!/usr/bin/env python3
"""Bucle de compilación offline para estadisticas-cliente.

Ejecuta Gradle sin red contra el repositorio local de ~/android-tools;
cada artefacto que falte se descarga con curl (prefetch.py) y se reintenta.
El proxy del entorno rompe las descargas desde Java, pero curl funciona.

Además de cada artefacto se descargan recursivamente los POM padre y los
BOM importados (scope=import): sin ellos, el BOM de Spring Boot no se
aplica y las versiones quedan vacías en modo offline.
"""
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

BASE = os.path.expanduser("~/android-tools")
PROJ = os.path.expanduser("~/workspace/estadisticas-cliente")
sys.path.insert(0, BASE)
import prefetch  # noqa: E402

ENV = dict(
    os.environ,
    JAVA_HOME=f"{BASE}/jdk",
    GRADLE_OPTS="-Xmx1536m -Dfile.encoding=UTF-8",
)
INIT = f"{BASE}/offline-init.gradle"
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
    """Descarga el artefacto y, recursivamente, sus POM padre e importados.

    Devuelve el diccionario de propiedades fusionado (propias + padres),
    útil para resolver versiones de BOMs importados.
    """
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
            parent_props = fetch_with_family(f"{pg}:{pa}:{pv}")
            merged = dict(parent_props)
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
    re.compile(r"could not resolve plugin artifact '([a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.+\-]+)'"),
    re.compile(r"Could not find ([a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.+\-]+)\."),
]
PATTERN_SIN_VERSION = re.compile(
    r"No cached version of ([a-zA-Z0-9_.\-]+:[a-zA-Z0-9_.\-]+): available")
VERSIONES_BOM = {
    "org.springframework.boot": "3.3.5",
    "org.junit.platform": "1.10.5",
    "org.junit.jupiter": "5.10.5",
    "org.junit.vintage": "5.10.5",
    "org.mockito": "5.11.0",
}
SEMILLAS = [
    "org.springframework.boot:spring-boot-dependencies:3.3.5",
    "org.springframework.boot:spring-boot-starter-web:3.3.5",
    "org.springframework.boot:spring-boot-starter-test:3.3.5",
    "org.junit.platform:junit-platform-launcher:1.10.5",
]
for gav in SEMILLAS:
    fetch_with_family(gav)
    print(f"semilla (con familia) {gav}", flush=True)

seen = set()
for round_no in range(1, 41):
    print(f"===== RONDA {round_no} =====", flush=True)
    r = subprocess.run(
        [f"{BASE}/gradle-8.9/bin/gradle", "--no-daemon", "--offline",
         "--refresh-dependencies", "--max-workers=1",
         "--init-script", INIT, "build", "--console=plain"],
        cwd=PROJ, env=ENV, capture_output=True, text=True,
    )
    out = r.stdout + r.stderr
    if r.returncode == 0:
        print("BUILD OK", flush=True)
        print("\n".join(out.splitlines()[-8:]), flush=True)
        sys.exit(0)
    missing = set()
    for pat in PATTERNS:
        missing.update(m.rstrip(".") for m in pat.findall(out))
    for ga in PATTERN_SIN_VERSION.findall(out):
        grupo = ga.split(":")[0]
        version = VERSIONES_BOM.get(grupo)
        if version:
            missing.add(f"{ga}:{version}")
        else:
            print(f"sin versión conocida para {ga}; se omite", flush=True)
    missing -= seen
    if not missing:
        print("SIN ARTEFACTOS NUEVOS QUE DESCARGAR; el fallo es otro:", flush=True)
        print("\n".join(out.splitlines()[-50:]), flush=True)
        sys.exit(1)
    print(f"faltan {len(missing)} artefactos; descargando…", flush=True)
    for gav in sorted(missing):
        seen.add(gav)
        fetch_with_family(gav)
        print(f"  descargado {gav}", flush=True)

print("Se agotaron las rondas sin completar la compilación.", flush=True)
sys.exit(1)
