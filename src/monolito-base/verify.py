import argparse, os, pathlib, shutil, subprocess
p = argparse.ArgumentParser(description="compila y prueba sin maven; requiere java 21")
p.add_argument('--jdbc-jar', help='ruta al driver jdbc de hsqldb (etapa 4 en adelante)')
args = p.parse_args()
base = pathlib.Path(__file__).resolve().parent
target = base / 'target' / 'local'
if target.exists(): shutil.rmtree(target)
target.mkdir(parents=True)
classes = target / 'classes'; classes.mkdir()
tests = target / 'tests'; tests.mkdir()
def run(*cmd):
    print('>', ' '.join(map(str, cmd)), flush=True)
    subprocess.run(list(map(str, cmd)), check=True, cwd=base)
def compile_dir(source, out, cp=None):
    files = sorted(source.rglob('*.java'))
    opts = ['javac', '--release', '21', '-encoding', 'UTF-8', '-d', out]
    if cp: opts.extend(['-cp', cp])
    run(*opts, *files)
compile_dir(base / 'src/main/java', classes)
resources = base / 'src/main/resources'
if resources.exists(): shutil.copytree(resources, classes, dirs_exist_ok=True)
cp = str(classes)
if args.jdbc_jar:
    jar = pathlib.Path(args.jdbc_jar).resolve()
    if not jar.is_file(): p.error('no existe el jar jdbc')
    cp += os.pathsep + str(jar)
compile_dir(base / 'src/test/java', tests, cp)
run('java', '-cp', cp + os.pathsep + str(tests), 'edu.icesi.smartgrid.ami.monolith.TestSuite')
run('jar', '--create', '--file', target / 'monolito-base.jar', '--main-class', 'edu.icesi.smartgrid.ami.monolith.Main', '-C', classes, '.')
run('java', '-cp', cp, 'edu.icesi.smartgrid.ami.monolith.Main', '--check')
