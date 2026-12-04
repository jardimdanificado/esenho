/**
 * Visual Brush Response Curves Editor Modal (Web port of BrushCurvesPanel.kt).
 */
(function (root) {
  'use strict';

  const CURVE_INPUTS = [
    { id: 'pressure', label: 'Pressure' },
    { id: 'speed', label: 'Speed' },
    { id: 'distance', label: 'Stroke Distance' },
    { id: 'time', label: 'Stroke Time' },
    { id: 'tilt', label: 'Stylus Tilt' },
    { id: 'direction', label: 'Stroke Direction' },
    { id: 'noise', label: 'Continuous Noise' }
  ];

  const CLASSIC_TARGETS = [
    { id: 1, name: 'Size', min: 1, max: 300, kind: 'slider', owner: '' },
    { id: 2, name: 'Opacity', min: 0, max: 100, kind: 'slider', owner: '' },
    { id: 3, name: 'Hardness', min: 0, max: 100, kind: 'slider', owner: 'classic' },
    { id: 4, name: 'Flow', min: 1, max: 100, kind: 'slider', owner: '' },
    { id: 5, name: 'Spacing', min: 1, max: 200, kind: 'slider', owner: '' },
    { id: 6, name: 'Roundness', min: 1, max: 100, kind: 'slider', owner: 'classic' },
    { id: 7, name: 'Angle', min: 0, max: 360, kind: 'slider', owner: 'classic' },
    { id: 8, name: 'Scatter', min: 0, max: 100, kind: 'slider', owner: 'classic' },
    { id: 9, name: 'Grain', min: 0, max: 100, kind: 'slider', owner: 'classic' },
    { id: 10, name: 'Smudge', min: 0, max: 100, kind: 'slider', owner: 'classic' },
    { id: 11, name: 'Wetness', min: 0, max: 100, kind: 'slider', owner: 'classic' },
    { id: 16, name: 'Size Jitter', min: 0, max: 100, kind: 'slider', owner: 'classic' },
    { id: 17, name: 'Angle Jitter', min: 0, max: 360, kind: 'slider', owner: 'classic' },
    { id: 18, name: 'Opacity Jitter', min: 0, max: 100, kind: 'slider', owner: 'classic' },
    { id: 23, name: 'Color Jitter', min: 0, max: 100, kind: 'slider', owner: 'classic' }
  ];

  function getAvailableTargets(host) {
    const targets = CLASSIC_TARGETS.filter((t) => host.curveRuntime ? host.curveRuntime.supports(t) : true);
    const wb = host?.activeWasmBrush;
    if (wb) {
      const info = wb.getInfo ? wb.getInfo() : wb.info;
      const wasmId = wb.id || info?.id || (typeof host.activeBrush === 'string' && host.activeBrush.startsWith('wasm_') ? host.activeBrush.slice(5) : null);
      if (wasmId && Array.isArray(info?.params)) {
        info.params.forEach((p, idx) => {
          targets.push({
            id: 10000 + idx,
            name: p.name || `Param ${idx}`,
            min: Number(p.min ?? 0),
            max: Number(p.max ?? 100),
            kind: p.type === 'choice' ? 'choice' : 'slider',
            options: Array.isArray(p.options) ? p.options : [],
            owner: `wasm:${wasmId}`
          });
        });
      }
    }
    return targets;
  }

  function openBrushCurvesModal(host, preselectParamId = null) {
    if (!host || !host.brushCurves) return;
    const existing = document.getElementById('esenho-brush-curves-modal');
    if (existing) existing.remove();

    const lib = host.brushCurves;
    const targets = getAvailableTargets(host);
    if (!targets.length) return;

    let selectedTarget = targets.find((t) => t.id === preselectParamId) ||
      targets.find((t) => lib.bindings.some((b) => b.target.id === t.id)) ||
      targets[0];

    const overlay = document.createElement('div');
    overlay.id = 'esenho-brush-curves-modal';
    overlay.style.cssText = 'position:fixed;inset:0;background:rgba(0,0,0,0.65);z-index:99999;display:flex;align-items:center;justify-content:center;padding:16px;';

    const card = document.createElement('div');
    card.style.cssText = 'width:520px;max-width:96vw;max-height:92vh;overflow:auto;background:#1e1e24;color:#f1f1f4;border:1px solid #3a3a46;border-radius:10px;padding:16px;font-family:system-ui,sans-serif;box-shadow:0 16px 48px rgba(0,0,0,0.6);display:flex;flex-direction:column;gap:12px;';

    const header = document.createElement('div');
    header.style.cssText = 'display:flex;align-items:center;justify-content:space-between;';
    header.innerHTML = '<strong style="font-size:15px;">Brush Response Curves</strong>';
    const closeBtn = document.createElement('button');
    closeBtn.textContent = '✕';
    closeBtn.style.cssText = 'background:transparent;border:none;color:#aaa;font-size:16px;cursor:pointer;padding:4px 8px;';
    closeBtn.onclick = () => overlay.remove();
    header.appendChild(closeBtn);
    card.appendChild(header);

    // Target parameter row
    const targetRow = document.createElement('div');
    targetRow.style.cssText = 'display:flex;gap:8px;align-items:center;';
    const targetSelect = document.createElement('select');
    targetSelect.style.cssText = 'flex:1;background:#2a2a33;color:#fff;border:1px solid #444;border-radius:6px;padding:6px 8px;';
    const statusBadge = document.createElement('span');
    statusBadge.style.cssText = 'font-size:11px;padding:3px 8px;border-radius:12px;background:#2c3e50;color:#8ecae6;';
    targetRow.appendChild(targetSelect);
    targetRow.appendChild(statusBadge);
    card.appendChild(targetRow);

    // Binding controls row
    const ctrlGrid = document.createElement('div');
    ctrlGrid.style.cssText = 'display:grid;grid-template-columns:1fr 1fr;gap:8px;';

    const inputSelect = document.createElement('select');
    inputSelect.style.cssText = 'background:#2a2a33;color:#fff;border:1px solid #444;border-radius:6px;padding:6px;';
    CURVE_INPUTS.forEach((inp) => {
      const opt = document.createElement('option');
      opt.value = inp.id;
      opt.textContent = inp.label;
      inputSelect.appendChild(opt);
    });

    const curveSelect = document.createElement('select');
    curveSelect.style.cssText = 'background:#2a2a33;color:#fff;border:1px solid #444;border-radius:6px;padding:6px;';

    const interpSelect = document.createElement('select');
    interpSelect.style.cssText = 'background:#2a2a33;color:#fff;border:1px solid #444;border-radius:6px;padding:6px;';
    [['smooth', 'Smooth (Hermite)'], ['linear', 'Linear'], ['steps', 'Steps']].forEach(([val, lbl]) => {
      const opt = document.createElement('option');
      opt.value = val;
      opt.textContent = lbl;
      interpSelect.appendChild(opt);
    });

    const scaleInput = document.createElement('input');
    scaleInput.type = 'number';
    scaleInput.min = '0.01';
    scaleInput.step = '0.5';
    scaleInput.title = 'Input scale';
    scaleInput.style.cssText = 'background:#2a2a33;color:#fff;border:1px solid #444;border-radius:6px;padding:6px;';

    ctrlGrid.appendChild(inputSelect);
    ctrlGrid.appendChild(curveSelect);
    ctrlGrid.appendChild(interpSelect);
    ctrlGrid.appendChild(scaleInput);
    card.appendChild(ctrlGrid);

    // Range & repeat row
    const rangeRow = document.createElement('div');
    rangeRow.style.cssText = 'display:flex;gap:10px;align-items:center;font-size:12px;';
    const lowLabel = document.createElement('label');
    lowLabel.textContent = 'Min % ';
    const lowInput = document.createElement('input');
    lowInput.type = 'number';
    lowInput.min = '0';
    lowInput.max = '100';
    lowInput.style.cssText = 'width:58px;background:#2a2a33;color:#fff;border:1px solid #444;border-radius:4px;padding:4px;';
    lowLabel.appendChild(lowInput);

    const highLabel = document.createElement('label');
    highLabel.textContent = 'Max % ';
    const highInput = document.createElement('input');
    highInput.type = 'number';
    highInput.min = '0';
    highInput.max = '100';
    highInput.style.cssText = 'width:58px;background:#2a2a33;color:#fff;border:1px solid #444;border-radius:4px;padding:4px;';
    highLabel.appendChild(highInput);

    const repeatLabel = document.createElement('label');
    repeatLabel.style.cssText = 'display:flex;align-items:center;gap:4px;margin-left:auto;';
    const repeatCheck = document.createElement('input');
    repeatCheck.type = 'checkbox';
    repeatLabel.appendChild(repeatCheck);
    repeatLabel.appendChild(document.createTextNode('Repeat'));

    rangeRow.appendChild(lowLabel);
    rangeRow.appendChild(highLabel);
    rangeRow.appendChild(repeatLabel);
    card.appendChild(rangeRow);

    // Interactive Curve Canvas
    const canvas = document.createElement('canvas');
    canvas.width = 480;
    canvas.height = 220;
    canvas.style.cssText = 'width:100%;height:220px;background:#141419;border:1px solid #3a3a46;border-radius:8px;cursor:crosshair;touch-action:none;';
    card.appendChild(canvas);
    const hint = document.createElement('div');
    hint.style.cssText = 'font-size:11px;color:#999;';
    hint.textContent = 'Click to add point · Drag to move · Double-click intermediate point to remove';
    card.appendChild(hint);

    // Action buttons
    const actions = document.createElement('div');
    actions.style.cssText = 'display:flex;gap:8px;flex-wrap:wrap;justify-content:space-between;';
    const mkBtn = (text, bg = '#2d2d38') => {
      const b = document.createElement('button');
      b.textContent = text;
      b.style.cssText = `background:${bg};color:#fff;border:1px solid #444;border-radius:6px;padding:6px 10px;cursor:pointer;font-size:12px;`;
      return b;
    };
    const bindBtn = mkBtn('Bind / Apply', '#2b6cb0');
    const saveCurveBtn = mkBtn('Save as New Curve');
    const unbindBtn = mkBtn('Unbind', '#742a2a');
    const resetBtn = mkBtn('Reset Tool');
    actions.append(bindBtn, saveCurveBtn, unbindBtn, resetBtn);
    card.appendChild(actions);

    overlay.appendChild(card);
    overlay.addEventListener('click', (e) => { if (e.target === overlay) overlay.remove(); });
    document.body.appendChild(overlay);

    // Editor state
    let editPoints = [[0, 0], [1, 1]];
    let editInterp = 'smooth';
    let draggingIdx = -1;

    function currentBinding() {
      return lib.bindings.find((b) => b.target.id === selectedTarget.id) || null;
    }

    function populateTargets() {
      targetSelect.innerHTML = '';
      targets.forEach((t) => {
        const opt = document.createElement('option');
        opt.value = String(t.id);
        const bound = lib.bindings.some((b) => b.target.id === t.id && b.enabled !== false);
        opt.textContent = (bound ? '● ' : '') + t.name;
        if (t.id === selectedTarget.id) opt.selected = true;
        targetSelect.appendChild(opt);
      });
    }

    function populateCurves(selectedId) {
      curveSelect.innerHTML = '';
      lib.curves.forEach((c) => {
        const opt = document.createElement('option');
        opt.value = c.id;
        opt.textContent = c.builtin ? c.name : `${c.name} (Custom)`;
        if (c.id === selectedId) opt.selected = true;
        curveSelect.appendChild(opt);
      });
    }

    function loadCurveDef(curveId) {
      const def = lib.curves.find((c) => c.id === curveId) || lib.curves[0];
      if (!def) return;
      editPoints = def.points.map((p) => [Number(p[0]), Number(p[1])]);
      editInterp = def.interpolation || 'smooth';
      interpSelect.value = editInterp;
      drawCanvas();
    }

    function syncFromTarget() {
      populateTargets();
      const b = currentBinding();
      statusBadge.textContent = b ? `Bound (${b.input})` : 'Unbound';
      const cid = b?.curveId || lib.curves[0]?.id || '';
      populateCurves(cid);
      inputSelect.value = b?.input || 'pressure';
      scaleInput.value = String(b?.scale ?? 1);
      lowInput.value = String(Math.round((b?.low ?? 0) * 100));
      highInput.value = String(Math.round((b?.high ?? 1) * 100));
      repeatCheck.checked = !!b?.repeat;
      loadCurveDef(cid);
    }

    function drawCanvas() {
      const ctx = canvas.getContext('2d');
      const w = canvas.width;
      const h = canvas.height;
      const pad = 14;
      const gw = w - pad * 2;
      const gh = h - pad * 2;
      ctx.clearRect(0, 0, w, h);

      // Grid
      ctx.strokeStyle = '#252530';
      ctx.lineWidth = 1;
      for (let i = 0; i <= 4; i++) {
        const gx = pad + (gw * i) / 4;
        const gy = pad + (gh * i) / 4;
        ctx.beginPath(); ctx.moveTo(gx, pad); ctx.lineTo(gx, pad + gh); ctx.stroke();
        ctx.beginPath(); ctx.moveTo(pad, gy); ctx.lineTo(pad + gw, gy); ctx.stroke();
      }
      ctx.setLineDash([4, 4]);
      ctx.strokeStyle = '#383848';
      ctx.beginPath(); ctx.moveTo(pad, pad + gh); ctx.lineTo(pad + gw, pad); ctx.stroke();
      ctx.setLineDash([]);

      // Curve
      try {
        const curve = new root.BrushResponseCurve(editPoints, editInterp);
        ctx.strokeStyle = '#60a5fa';
        ctx.lineWidth = 2.5;
        ctx.beginPath();
        for (let px = 0; px <= gw; px += 2) {
          const t = px / gw;
          const y = curve.valueAt(t);
          const cy = pad + (1 - y) * gh;
          if (px === 0) ctx.moveTo(pad + px, cy);
          else ctx.lineTo(pad + px, cy);
        }
        ctx.stroke();
      } catch (_) {}

      // Points
      editPoints.forEach(([px, py], idx) => {
        const cx = pad + px * gw;
        const cy = pad + (1 - py) * gh;
        ctx.fillStyle = idx === draggingIdx ? '#fbbf24' : '#f8fafc';
        ctx.strokeStyle = '#3b82f6';
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.arc(cx, cy, 5.5, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
      });
    }

    function eventToNorm(ev) {
      const rect = canvas.getBoundingClientRect();
      const pad = 14;
      const sx = ((ev.clientX - rect.left) / rect.width) * canvas.width;
      const sy = ((ev.clientY - rect.top) / rect.height) * canvas.height;
      const nx = Math.max(0, Math.min(1, (sx - pad) / (canvas.width - pad * 2)));
      const ny = Math.max(0, Math.min(1, 1 - (sy - pad) / (canvas.height - pad * 2)));
      return [nx, ny];
    }

    canvas.addEventListener('pointerdown', (ev) => {
      const [nx, ny] = eventToNorm(ev);
      let hit = -1;
      let best = 0.06;
      editPoints.forEach(([px, py], i) => {
        const d = Math.hypot(px - nx, py - ny);
        if (d < best) { best = d; hit = i; }
      });
      if (hit >= 0) {
        draggingIdx = hit;
      } else if (editPoints.length < 32) {
        const clampedX = Math.max(0.001, Math.min(0.999, nx));
        editPoints.push([clampedX, ny]);
        editPoints.sort((a, b) => a[0] - b[0]);
        draggingIdx = editPoints.findIndex((p) => p[0] === clampedX && p[1] === ny);
      }
      canvas.setPointerCapture(ev.pointerId);
      drawCanvas();
    });

    canvas.addEventListener('pointermove', (ev) => {
      if (draggingIdx < 0) return;
      const [nx, ny] = eventToNorm(ev);
      if (draggingIdx === 0) {
        editPoints[0][1] = ny;
      } else if (draggingIdx === editPoints.length - 1) {
        editPoints[draggingIdx][1] = ny;
      } else {
        const minX = editPoints[draggingIdx - 1][0] + 0.005;
        const maxX = editPoints[draggingIdx + 1][0] - 0.005;
        editPoints[draggingIdx][0] = Math.max(minX, Math.min(maxX, nx));
        editPoints[draggingIdx][1] = ny;
      }
      drawCanvas();
    });

    canvas.addEventListener('pointerup', () => { draggingIdx = -1; drawCanvas(); });
    canvas.addEventListener('dblclick', (ev) => {
      const [nx, ny] = eventToNorm(ev);
      const hit = editPoints.findIndex(([px, py], i) => i > 0 && i < editPoints.length - 1 && Math.hypot(px - nx, py - ny) < 0.06);
      if (hit > 0) {
        editPoints.splice(hit, 1);
        drawCanvas();
      }
    });

    targetSelect.onchange = () => {
      const id = Number(targetSelect.value);
      selectedTarget = targets.find((t) => t.id === id) || targets[0];
      syncFromTarget();
    };
    curveSelect.onchange = () => loadCurveDef(curveSelect.value);
    interpSelect.onchange = () => { editInterp = interpSelect.value; drawCanvas(); };

    saveCurveBtn.onclick = () => {
      const name = prompt('Curve name:');
      if (!name || !name.trim()) return;
      const id = `user_${Date.now().toString(36)}`;
      if (lib.save({ id, name: name.trim(), interpolation: editInterp, points: editPoints })) {
        populateCurves(id);
        curveSelect.value = id;
      } else {
        alert('A curve with that name already exists.');
      }
    };

    bindBtn.onclick = () => {
      let curveId = curveSelect.value;
      const curDef = lib.curves.find((c) => c.id === curveId);
      const modified = !curDef ||
        curDef.interpolation !== editInterp ||
        JSON.stringify(curDef.points) !== JSON.stringify(editPoints);
      if (modified) {
        if (curDef && !curDef.builtin) {
          lib.save({ id: curDef.id, name: curDef.name, interpolation: editInterp, points: editPoints });
        } else {
          const autoName = `${selectedTarget.name} (${inputSelect.value})`;
          const newId = `user_${Date.now().toString(36)}`;
          lib.save({ id: newId, name: autoName, interpolation: editInterp, points: editPoints });
          curveId = newId;
        }
      }
      lib.bind({
        curveId,
        target: selectedTarget,
        input: inputSelect.value,
        scale: Math.max(0.001, Number(scaleInput.value) || 1),
        repeat: repeatCheck.checked,
        low: Math.max(0, Math.min(1, (Number(lowInput.value) || 0) / 100)),
        high: Math.max(0, Math.min(1, (Number(highInput.value) || 100) / 100)),
        enabled: true
      });
      syncFromTarget();
    };

    unbindBtn.onclick = () => {
      lib.unbind(selectedTarget.id);
      syncFromTarget();
    };

    resetBtn.onclick = () => {
      lib.resetActiveBindings();
      syncFromTarget();
    };

    syncFromTarget();
  }

  if (root) {
    root.openBrushCurvesModal = openBrushCurvesModal;
  }
})(typeof globalThis !== 'undefined' ? globalThis : this);
