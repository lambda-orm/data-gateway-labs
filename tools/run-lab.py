#!/usr/bin/env python3
"""Runs a lab as its README says, to check it end to end: in a new folder, each 'Create file "x"' block is written
and each `sh` block runs, in order, in one bash session (its `cd` and the variables of its .env stay). What a person
answers, the run gives with a flag: --yes to the commands that ask. The data of source/ is taken from this repository
(not from GitHub, where it may not be yet), and `go install` and the PATH are left to the machine.

    python3 tools/run-lab.py labs/cli/02-extend-model [--keep] [--image flaviorita/data-gateway:local]
                             [--npm @lambdaorm/data-gateway-client-node=/path/to/package.tgz]
                             [--go github.com/lambda-orm/data-gateway/packages/client-go=/path/to/client-go]
                             [--nuget /folder/of/packages] [--maven /a/maven/repository]
                             [--cargo lambdaorm-data-gateway-client=/path/to/client-rust]
                             [--pip lambdaorm-data-gateway-client=/path/to/client-python]

--go replaces a module by a folder (go mod edit -replace), --nuget adds a folder of packages to `dotnet add package`
and --maven is the local repository of Maven and Gradle (mavenLocal()), --cargo takes a crate from a folder
(`cargo add --path`) and --pip a package from a folder (`pip install /path`): the clients not published yet. dotnet, mvn and
gradle run in Docker when they are not installed (their caches in ~/.cache/data-gateway-labs).

It refuses to start while a lab is running (containers lab-*), and always removes its containers at the end.
"""
import os
import re
import shlex
import subprocess
import sys
import tempfile
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
RAW = "https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/"
ASK = re.compile(r"^dgw (push|import|seed|pull|introspect|incorporate|migrate --to)\b")


def blocks(readme):
    """The blocks of a README: (the text before it, its language, its content)"""
    out = []
    before = []
    lines = readme.splitlines()
    i = 0
    while i < len(lines):
        m = re.match(r"^```(\w*)\s*$", lines[i])
        if m:
            lang, body = m.group(1), []
            i += 1
            while i < len(lines) and not lines[i].startswith("```"):
                body.append(lines[i])
                i += 1
            out.append(("\n".join(before[-3:]), lang, "\n".join(body)))
            before = []
        else:
            if lines[i].strip():
                before.append(lines[i])
        i += 1
    return out


CACHE = Path.home() / ".cache" / "data-gateway-labs"


def tools(nuget=None, maven=None):
    """dotnet, mvn and gradle in Docker when they are not installed: the folder of the lab mounted where it is"""
    mounts = f'-v "$PWD:$PWD" -w "$PWD" -v {CACHE}:/cache'
    if nuget:
        mounts += f" -v {shlex.quote(nuget)}:{shlex.quote(nuget)}"
    repo = maven or "/cache/m2"
    if maven:
        mounts += f" -v {shlex.quote(maven)}:{shlex.quote(maven)}"
    user = '--user "$(id -u):$(id -g)"'
    dotnet_env = ("-e HOME=/cache -e DOTNET_CLI_HOME=/cache -e NUGET_PACKAGES=/cache/nuget -e DOTNET_CLI_TELEMETRY_OPTOUT=1"
                  " -e DOTNET_NOLOGO=1 -e LAB_API_KEY")
    # dotnet runs as root in its image (its named mutexes), and gives back what it wrote
    dotnet = ("dotnet() { docker run --rm --network host " + mounts + " " + dotnet_env
              + """ mcr.microsoft.com/dotnet/sdk:8.0 sh -c 'dotnet "$@"; s=$?; chown -R "$OWNER" "$PWD" /cache; exit $s' dotnet "$@"; }""")
    dotnet = dotnet.replace(" mcr.microsoft.com", ' -e OWNER="$(id -u):$(id -g)" mcr.microsoft.com', 1)
    mvn = ("mvn() { docker run --rm --network host " + user + " " + mounts
           + f' -e HOME=/cache -e MAVEN_CONFIG=/cache/.m2 -e LAB_API_KEY maven:3.9-eclipse-temurin-21 mvn -Dmaven.repo.local={repo} "$@"; }}')
    gradle = ("gradle() { docker run --rm --network host " + user + " " + mounts
              + f' -e HOME=/cache -e GRADLE_USER_HOME=/cache/gradle -e LAB_API_KEY gradle:8.14-jdk21 gradle -Dmaven.repo.local={repo} "$@"; }}')
    return [
        f"mkdir -p {CACHE}",
        "command -v dotnet >/dev/null || " + dotnet,
        "command -v mvn >/dev/null || " + mvn,
        "command -v gradle >/dev/null || " + gradle,
    ]


def script_of(lab, image=None, packages=None, go=None, nuget=None, maven=None, cargo=None, pip=None):
    readme = (lab / "README.md").read_text()
    parts = ["set -o pipefail", 'cleanup() { [ -f docker-compose.yaml ] && docker compose down -v >/dev/null 2>&1; }', "trap cleanup EXIT"]
    parts += tools(nuget, maven)
    for before, lang, body in blocks(readme):
        created = re.search(r'Create file "([^"]+)"', before)
        if created:
            name = created.group(1)
            if image and name == "docker-compose.yaml":
                body = body.replace("flaviorita/data-gateway:latest", image)
            if maven and name.endswith(".gradle.kts"):
                body = body.replace("mavenCentral()", "mavenLocal()\n    mavenCentral()", 1)
            folder = os.path.dirname(name)
            if folder:
                parts.append(f"mkdir -p {shlex.quote(folder)}")
            parts.append(f"cat > {shlex.quote(name)} <<'LAB_EOF'\n{body}\nLAB_EOF")
            continue
        if lang != "sh":
            continue
        for line in body.splitlines():
            command = line.strip()
            if not command or command.startswith("#"):
                continue
            if command.startswith(("go install", "export PATH", "echo 'export PATH")):
                continue
            if command.startswith("wget " + RAW):
                path = command.split(RAW, 1)[1].split()[0]
                command = f"cp {shlex.quote(str(REPO / path))} ."
            elif command.startswith("npm install") and packages:
                for package, tarball in packages.items():
                    command = re.sub(rf"(?<![\w@/-]){re.escape(package)}(?![\w/-])", tarball, command)
            elif command.startswith("go get ") and go:
                for module, folder in go.items():
                    if module in command:
                        command = f"go mod edit -replace={module}={folder} && {command.replace('@latest', '')}"
            elif re.match(r"^(\.venv/bin/)?(python3? -m )?pip install ", command) and pip:
                for package, folder in pip.items():
                    command = re.sub(rf"(?<![\w-]){re.escape(package)}(?![\w-])", shlex.quote(folder), command)
            elif command.startswith("cargo add ") and cargo:
                for crate, folder in cargo.items():
                    command = re.sub(rf"(?<![\w-]){re.escape(crate)}(?![\w-])", f"--path {shlex.quote(folder)}", command)
            elif command.startswith("dotnet add package") and nuget:
                command += f" --source {shlex.quote(nuget)}"
            elif ASK.match(command) and "--yes" not in command and "--dry-run" not in command:
                command += " --yes"
            if command.startswith("docker compose up"):
                # the gateway starts after its database: wait until it serves
                command += "; for i in $(seq 1 60); do docker logs lab-data-gateway 2>&1 | grep -q 'management listening' && break; sleep 2; done"
            parts.append(f"echo {shlex.quote('$ ' + command)}")
            parts.append(command + ' || { echo "✗ failed: $?"; exit 1; }')
    return "\n".join(parts) + "\n"


def main():
    lab = Path(sys.argv[1]).resolve()
    keep = "--keep" in sys.argv
    image = sys.argv[sys.argv.index("--image") + 1] if "--image" in sys.argv else None
    packages = dict(a.split("=", 1) for i, a in enumerate(sys.argv) if i > 0 and sys.argv[i - 1] == "--npm")
    go = dict(a.split("=", 1) for i, a in enumerate(sys.argv) if i > 0 and sys.argv[i - 1] == "--go")
    nuget = sys.argv[sys.argv.index("--nuget") + 1] if "--nuget" in sys.argv else None
    maven = sys.argv[sys.argv.index("--maven") + 1] if "--maven" in sys.argv else None
    cargo = dict(a.split("=", 1) for i, a in enumerate(sys.argv) if i > 0 and sys.argv[i - 1] == "--cargo")
    pip = dict(a.split("=", 1) for i, a in enumerate(sys.argv) if i > 0 and sys.argv[i - 1] == "--pip")
    running = subprocess.run(["docker", "ps", "--format", "{{.Names}}"], capture_output=True, text=True).stdout.split()
    if any(n.startswith("lab-") for n in running):
        sys.exit(f"a lab is running ({', '.join(n for n in running if n.startswith('lab-'))}): stop it first")
    work = Path(tempfile.mkdtemp(prefix=f"run-{lab.name}-"))
    script = script_of(lab, image, packages, go, nuget, maven, cargo, pip)
    (work / "run.sh").write_text(script)
    env = dict(os.environ, DGW_CONFIG=str(work / "dgw" / "config.yaml"), DGW_SESSIONS=str(work / "dgw" / "sessions.yaml"))
    print(f"running {lab.name} in {work}", flush=True)
    result = subprocess.run(["bash", str(work / "run.sh")], cwd=work, env=env)
    if not keep and result.returncode == 0:
        subprocess.run(["rm", "-rf", str(work)])
    sys.exit(result.returncode)


if __name__ == "__main__":
    main()
