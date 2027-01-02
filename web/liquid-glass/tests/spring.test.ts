import test from 'node:test';
import assert from 'node:assert/strict';
import { SPRING_TAB, stepSpring, springSettled, clamp } from '../src/glass/spring.ts';

test('spring 0.42 underdamped overshoots target then settles', () => {
  let s = { x: 0, v: 0 };
  let overshoot = 0;
  for (let i = 0; i < 240; i++) {
    s = stepSpring(s, 100, 1 / 120, SPRING_TAB);
    overshoot = Math.max(overshoot, s.x - 100);
  }
  // 欠阻尼（ζ=0.42）必然过冲，且过冲量应明显（> 10%）
  assert.ok(overshoot > 10, `expected visible overshoot, got ${overshoot}`);
  // 2 秒内必须收敛到目标
  assert.ok(Math.abs(s.x - 100) < 0.5, `should settle near target, got ${s.x}`);
  assert.ok(Math.abs(s.v) < 5, `velocity should decay, got ${s.v}`);
});

test('spring is frame-rate independent (60fps vs 120fps within tolerance)', () => {
  let a = { x: 0, v: 0 };
  let b = { x: 0, v: 0 };
  for (let i = 0; i < 60; i++) a = stepSpring(a, 240, 1 / 60, SPRING_TAB);
  for (let i = 0; i < 120; i++) b = stepSpring(b, 240, 1 / 120, SPRING_TAB);
  assert.ok(Math.abs(a.x - b.x) < 1.5, `60fps=${a.x} 120fps=${b.x}`);
});

test('spring does not blow up with a huge dt', () => {
  let s = { x: 0, v: 0 };
  for (let i = 0; i < 60; i++) s = stepSpring(s, 320, 0.5, SPRING_TAB);
  assert.ok(Number.isFinite(s.x) && Number.isFinite(s.v));
  assert.ok(Math.abs(s.x - 320) < 1, `should still settle, got ${s.x}`);
});

test('settled predicate and clamp behave', () => {
  assert.equal(springSettled({ x: 100.0001, v: 0.001 }, 100), true);
  assert.equal(springSettled({ x: 90, v: 10 }, 100), false);
  assert.equal(clamp(5, 0, 3), 3);
  assert.equal(clamp(-1, 0, 3), 0);
});
