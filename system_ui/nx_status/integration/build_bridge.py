"""Compile exact CP3A bridge references; compile-only stubs never enter the DEX."""
from pathlib import Path
import subprocess
import shutil
import hashlib
import json

HERE = Path(__file__).resolve().parent
COMPONENT = HERE.parent
SDK = Path('/Users/minthanhtut/Library/Android/sdk')
BUILD = HERE / 'out'
ANDROID = SDK / 'platforms/android-37.0/android.jar'


def run(*args):
    subprocess.run([str(x) for x in args], check=True)


def main():
    BUILD.mkdir(exist_ok=True)
    source = BUILD / 'stub-source'
    stub_classes = BUILD / 'stub-classes'
    classes = BUILD / 'classes'
    dex = BUILD / 'dex'
    for folder in (source, stub_classes, classes, dex):
        if folder.exists():
            shutil.rmtree(folder)
        folder.mkdir()
    stubs = {
        'androidx/compose/runtime/Composer.java': 'package androidx.compose.runtime; public interface Composer {}',
        'androidx/compose/ui/Modifier.java': 'package androidx.compose.ui; public interface Modifier {}',
        'kotlin/jvm/functions/Function0.java': 'package kotlin.jvm.functions; public interface Function0<R> {}',
        'com/android/systemui/statusbar/pipeline/battery/ui/viewmodel/BatteryViewModel.java':
            'package com.android.systemui.statusbar.pipeline.battery.ui.viewmodel; public final class BatteryViewModel {}',
        'com/android/systemui/statusbar/pipeline/battery/ui/composable/UnifiedBatteryKt.java': '''
package com.android.systemui.statusbar.pipeline.battery.ui.composable;
import androidx.compose.runtime.Composer;
import androidx.compose.ui.Modifier;
import kotlin.jvm.functions.Function0;
import com.android.systemui.statusbar.pipeline.battery.ui.viewmodel.BatteryViewModel;
public final class UnifiedBatteryKt {
 public static void UnifiedBattery(BatteryViewModel model, Function0<?> provider, Modifier modifier, Composer composer, int flags) {}
}''',
        'androidx/compose/animation/core/AnimationSpec.java': 'package androidx.compose.animation.core; public interface AnimationSpec {}',
        'androidx/compose/animation/core/FiniteAnimationSpec.java':
            'package androidx.compose.animation.core; public interface FiniteAnimationSpec extends AnimationSpec {}',
        'androidx/compose/animation/core/DurationBasedAnimationSpec.java':
            'package androidx.compose.animation.core; public interface DurationBasedAnimationSpec extends FiniteAnimationSpec {}',
        'androidx/compose/animation/core/SnapSpec.java':
            'package androidx.compose.animation.core; public final class SnapSpec implements DurationBasedAnimationSpec { public SnapSpec(int delay) {} }',
        'androidx/compose/animation/core/AnimateAsState.java':
            'package androidx.compose.animation.core; public final class AnimateAsState {}',
        # The real JVM name is animateColorAsState-euL9pac; NxQsColorRetarget renames the reference in the DEX.
        'androidx/compose/animation/SingleValueAnimationKt.java': '''
package androidx.compose.animation;
import androidx.compose.animation.core.AnimateAsState;
import androidx.compose.animation.core.FiniteAnimationSpec;
import androidx.compose.runtime.Composer;
public final class SingleValueAnimationKt {
 public static AnimateAsState animateColorAsState_euL9pac(long color, FiniteAnimationSpec spec, String label, Composer composer, int changed, int defaults) { return null; }
}''',
        'com/android/systemui/volume/panel/shared/model/VolumePanelGlobalStateChangedSource.java':
            'package com.android.systemui.volume.panel.shared.model; public final class VolumePanelGlobalStateChangedSource {}',
        'com/android/systemui/volume/panel/domain/interactor/VolumePanelGlobalStateInteractor.java': '''
package com.android.systemui.volume.panel.domain.interactor;
import com.android.systemui.volume.panel.shared.model.VolumePanelGlobalStateChangedSource;
public final class VolumePanelGlobalStateInteractor {
 public final void setVisible(boolean visible, VolumePanelGlobalStateChangedSource source) {}
}''',
    }
    for name, content in stubs.items():
        path = source / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content + '\n')
    run('javac', '-Xlint:all', '-d', stub_classes, *sorted(source.rglob('*.java')))
    sources = sorted((COMPONENT / 'src').rglob('*.java')) + sorted((HERE / 'src').rglob('*.java'))
    run('javac', '-Xlint:all', '-classpath', f'{ANDROID}:{stub_classes}', '-d', classes, *sources)
    classpath = BUILD / 'compile-only-stubs.jar'
    run('jar', 'cf', classpath, '-C', stub_classes, '.')
    inputs = sorted(classes.rglob('*.class'))
    assert all(p.relative_to(classes).as_posix().startswith('dev/nx1/status/') for p in inputs)
    run(SDK / 'build-tools/36.1.0/d8', '--min-api', '36', '--lib', ANDROID,
        '--classpath', classpath, '--output', dex, *inputs)
    output = dex / 'classes.dex'
    evidence = {'dex': str(output), 'sha256': hashlib.sha256(output.read_bytes()).hexdigest(),
                'bytes': output.stat().st_size, 'compile_only_stub_files': list(stubs),
                'class_files': [p.relative_to(classes).as_posix() for p in inputs],
                'sources': {str(p): hashlib.sha256(p.read_bytes()).hexdigest() for p in sources},
                'stubs_packaged': False, 'runtime_validated': False}
    (BUILD / 'build-evidence.json').write_text(json.dumps(evidence, indent=2) + '\n')
    print(json.dumps({k: evidence[k] for k in ['dex', 'sha256', 'bytes', 'stubs_packaged']}, indent=2))


if __name__ == '__main__':
    main()
