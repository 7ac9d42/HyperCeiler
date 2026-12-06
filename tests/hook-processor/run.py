"""Compare registry output across locales and, optionally, successive offline Gradle builds."""

import argparse
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile


ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / 'library/processor/src/main/java/com/hchen/database'


def mutation_sequence(gradle, work, processor, java_bin):
    project = work / 'gradle-fixture'
    project.mkdir()
    phases = ('initial', 'added', 'modified', 'deleted')
    names = ('retained', *phases)
    (project / 'settings.gradle').write_text('rootProject.name = "hook-registry-fixture"\ninclude ' + ', '.join(map(repr, names)))
    with zipfile.ZipFile(project / 'processor.jar', 'w') as jar:
        for file in processor.rglob('*.class'):
            jar.write(file, file.relative_to(processor).as_posix())
        # Identical discovery contract to AutoService; deliberately no incremental declaration.
        jar.writestr('META-INF/services/javax.annotation.processing.Processor', 'com.hchen.database.HookBaseProcessor\n')
    (project / 'build.gradle').write_text('''subprojects {
        apply plugin: 'java'
        dependencies {
            compileOnly files(rootProject.file('processor.jar'))
            annotationProcessor files(rootProject.file('processor.jar'))
        }
        tasks.withType(JavaCompile).configureEach {
            options.incremental = true
            options.release = 25
        }
    }
    ''')

    dirs = {name: project / name / 'src/main/java/fixture' for name in names}
    header = 'package fixture; import com.hchen.database.HookBase;\n'
    for directory in dirs.values():
        directory.mkdir(parents=True)
        for name, device in (('Phone', 2), ('Pad', 1)):
            (directory / f'{name}.java').write_text(header + f'''
                @HookBase(targetPackage = "com.miui.home", deviceType = {device}) public class {name} {{}}
            ''')

    base_pkg = 'com/sevtinge/hyperceiler/libhook/base'
    expected_permanent = {
        ('fixture.Phone', '"com.miui.home", -1, -1, -1.0F, -1.0F, 2'),
        ('fixture.Pad', '"com.miui.home", -1, -1, -1.0F, -1.0F, 1'),
    }

    def registry(name):
        source = project / name / 'build/generated/sources/annotationProcessor/java/main' / base_pkg / 'DataBase.java'
        lines = re.findall(r'dataMap.put\("([^"]+)", new DataBase\(([^)]+)\)\);', source.read_text(encoding='utf-8'))
        assert len(lines) == len(set(lines)), f'{name}: duplicate registry lines'
        return set(lines)

    def compiled(name):
        return project / name / 'build/classes/java/main'

    test = work / 'matcher'
    test.mkdir()
    stubs = {
        'com.sevtinge.hyperceiler.common.log.XposedLog': 'public class XposedLog { public static void d(String... s) {} }',
        'com.sevtinge.hyperceiler.common.utils.PrefsBridge': 'public class PrefsBridge { public static boolean getBoolean(String k) { return false; } }',
        'com.sevtinge.hyperceiler.libhook.safecrash.CrashScope': '''public class CrashScope {
            public static String getSafeModeConfigKey(String p) { return null; }
            public static boolean isPackageInSafeModeProp(String p) { return false; }
        }''',
        'com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper': '''public class DeviceHelper {
            public static boolean pad;
            public static class Miui { public static boolean isPad() { return pad; } }
            public static class System {
                public static int getAndroidVersion() { return 37; }
                public static float getHyperOSVersion() { return 4f; }
            }
        }''',
    }
    stub_paths = []
    for qualified, body in stubs.items():
        package, cls = qualified.rsplit('.', 1)
        file = test / (cls + '.java')
        file.write_text(f'package {package};\n{body}\n')
        stub_paths.append(file)

    retained_extra = dirs['retained'] / 'Extra.java'
    for phase in phases:
        expected = set(expected_permanent)
        if phase == 'added' or phase == 'modified':
            package = 'com.miui.calendar' if phase == 'added' else 'com.miui.weather2'
            sdk, device = (-1, 0) if phase == 'added' else (37, 1)
            contents = header + f'''
                @HookBase(targetPackage = "{package}", minSdk = {sdk}, deviceType = {device}) public class Extra {{}}
            '''
            retained_extra.write_text(contents)
            (dirs[phase] / 'Extra.java').write_text(contents)
            expected.add(('fixture.Extra', f'"{package}", {sdk}, -1, -1.0F, -1.0F, {device}'))
        elif phase == 'deleted':
            assert retained_extra.resolve() == (project.resolve() / 'retained/src/main/java/fixture/Extra.java')
            retained_extra.unlink()
        # The comparison project has never been compiled; retained keeps all prior outputs and Gradle state.
        command = [str(gradle.resolve()), '--offline', '--no-daemon', '--no-build-cache', '--console=plain',
                   ':retained:compileJava', f':{phase}:compileJava']
        result = subprocess.run(command, cwd=project, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=80)
        if result.returncode:
            raise RuntimeError(result.stdout)
        assert registry('retained') == registry(phase) == expected, f'{phase}: stale or incomplete registry'
        assert (compiled('retained') / 'fixture/Extra.class').is_file() == (phase in ('added', 'modified'))
        if phase == 'initial':
            subprocess.run([str(java_bin / 'javac'), '-proc:none', '-cp', str(compiled('retained')), '-d', str(test),
                            str(ROOT / 'library/libhook/src/main/java' / base_pkg / 'ModuleMatcher.java'),
                            str(Path(__file__).with_name('RegistryMatchTest.java')), *stub_paths], check=True, timeout=30)
        subprocess.run([str(java_bin / 'java'), '-cp', os.pathsep.join(map(str, (test, compiled('retained')))),
                        'RegistryMatchTest', phase], check=True, timeout=15)
        print(f'Hook registry: {phase} retained Gradle build equals clean build; runtime matching passed', flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--gradle', type=Path, help='Local Gradle executable (no downloads); check add/modify/delete builds')
    args = parser.parse_args()
    java_bin = Path(os.environ['JAVA_HOME']) / 'bin' if os.environ.get('JAVA_HOME') else Path()
    javac = str(java_bin / 'javac')
    with tempfile.TemporaryDirectory(prefix='hc-hook-processor-') as temp:
        work = Path(temp)
        stub = work / 'AutoService.java'
        stub.write_text('package com.google.auto.service; public @interface AutoService { Class<?>[] value(); }',
                        encoding='utf-8')
        processor = work / 'processor'
        processor.mkdir()
        subprocess.run([javac, '--release', '25', '-d', str(processor), str(stub),
                        str(SOURCE / 'HookBase.java'), str(SOURCE / 'HookBaseProcessor.java')], check=True, timeout=30)
        hook = work / 'Fixture.java'
        hook.write_text('''
            package fixture;
            import com.hchen.database.HookBase;
            @HookBase(targetPackage = "system", minSdk = 36, maxSdk = 37, minOSVersion = 3.5F, deviceType = 2)
            public class Fixture {}
            @HookBase(targetPackage = "com.miui.home")
            class Defaults {}
        ''', encoding='utf-8')
        registries = []
        for language, country in [('en', 'US'), ('ar', 'EG')]:
            output = work / language
            output.mkdir()
            subprocess.run([javac, f'-J-Duser.language={language}', f'-J-Duser.country={country}', '--release', '25',
                            '-cp', str(processor), '-processorpath', str(processor),
                            '-processor', 'com.hchen.database.HookBaseProcessor',
                            '-s', str(output), '-d', str(output), str(hook)], check=True, timeout=30)
            registries.append((output / 'com/sevtinge/hyperceiler/libhook/base/DataBase.java').read_bytes())
        assert registries[0] == registries[1], 'generated registry depends on the build locale'
        assert b'dataMap.put("fixture.Fixture", new DataBase("system", 36, 37, 3.5F, -1.0F, 2));' in registries[0]
        assert b'dataMap.put("fixture.Defaults", new DataBase("com.miui.home", -1, -1, -1.0F, -1.0F, 0));' in registries[0]
        print('Hook registry: generated sources compile and match under en-US and ar-EG', flush=True)
        if args.gradle is not None:
            mutation_sequence(args.gradle, work, processor, java_bin)
        else:
            print('SKIP: use --gradle with a cached distribution for the mutation sequence')


if __name__ == '__main__':
    main()
