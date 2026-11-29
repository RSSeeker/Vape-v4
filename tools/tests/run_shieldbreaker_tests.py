#!/usr/bin/env python3
"""Exercise the production ShieldBreaker state machine with headless game doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile
from run_combat_module_tests import STUBS as COMBAT_STUBS

ROOT = Path(__file__).resolve().parents[2]
STUBS = dict(COMBAT_STUBS)
STUBS.pop('gg/vape/module/combat/ShieldBreaker.java')
STUBS['gg/vape/module/combat/HitSwap.java'] = 'package gg.vape.module.combat; import gg.vape.module.Mod; public class HitSwap extends Mod {}'
STUBS['gg/vape/wrapper/impl/ForgeVersion.java'] = 'package gg.vape.wrapper.impl; public class ForgeVersion { public static final ForgeVersion MC_1_20_6=new ForgeVersion(); public boolean modern=true; public boolean d(){return modern;} }'
PRODUCTION = [
    'src/main/java/gg/vape/module/combat/ShieldBreaker.java',
    'src/main/java/gg/vape/module/combat/CombatSwapCoordinator.java',
    'src/main/java/gg/vape/module/combat/automace/AutoMaceAttackGate.java',
    'src/main/java/gg/vape/input/AttackClickContext.java',
    'tools/tests/ShieldBreakerTest.java',
]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java', default='java')
    parser.add_argument('--javac', default='javac')
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix='vape-shieldbreaker-') as directory:
        base = Path(directory)
        classes = base / 'classes'
        classes.mkdir()
        sources = []
        for name, text in STUBS.items():
            path = base / 'stubs' / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding='utf-8')
            sources.append(str(path))
        subprocess.run([args.javac, '--release', '8', '-encoding', 'UTF-8', '-d', str(classes)]
                       + sources + [str(ROOT / name) for name in PRODUCTION], cwd=ROOT, check=True)
        subprocess.run([args.java, '-cp', str(classes), 'ShieldBreakerTest'], cwd=ROOT, check=True)

if __name__ == '__main__':
    main()
