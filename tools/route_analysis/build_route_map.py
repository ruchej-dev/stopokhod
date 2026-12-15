#!/usr/bin/env python3
"""Builds an interactive Leaflet map for reviewing and manually editing corrected routes."""
import sqlite3, json, os, sys, statistics
from datetime import datetime, timezone
from correction_prototype import correct_route, hav

DB = sys.argv[1] if len(sys.argv) > 1 else 'device_dump/stopokhod.db'
OUT = sys.argv[2] if len(sys.argv) > 2 else 'route_map.html'
GPX_DIR = 'corrected'
os.makedirs(GPX_DIR, exist_ok=True)

con = sqlite3.connect(DB)
con.row_factory = sqlite3.Row

def route_stats(points):
    if len(points) < 2:
        return {'points': len(points), 'lengthM': 0, 'maxKmh': 0, 'medianKmh': 0}
    dist = 0.0
    speeds = []
    for i in range(1, len(points)):
        a, b = points[i - 1], points[i]
        d = hav(a['latitude'], a['longitude'], b['latitude'], b['longitude'])
        dt = max((b['elapsed_ms'] - a['elapsed_ms']) / 1000.0, 0.001)
        dist += d
        speeds.append(d / dt * 3.6)
    return {
        'points': len(points),
        'lengthM': round(dist, 1),
        'maxKmh': round(max(speeds), 1),
        'medianKmh': round(statistics.median(speeds), 2),
    }

tracks = []
for row in con.execute('select * from workout_session order by started_at_ms'):
    sid = row['id']
    pts = [dict(r) for r in con.execute(
        'select point_index,elapsed_ms,latitude,longitude,accuracy_m from workout_track_point '
        'where session_id=? order by point_index', (sid,))]
    if not pts:
        continue
    smoothed, rej1, rej2, accepted = correct_route(pts)
    rejected_idx = {r[0] for r in rej1} | {r[0] for r in rej2}
    rejected = [p for p in pts if p['point_index'] in rejected_idx]
    ts = datetime.fromtimestamp(row['started_at_ms'] / 1000, tz=timezone.utc).strftime('%d %b %H:%M UTC')
    tracks.append({
        'id': sid,
        'label': f"#{sid} · {ts}",
        'workout': {
            'steps': row['steps'],
            'distanceRawM': round(row['distance_m'], 1),
            'maxSpeedRawKmh': round(row['max_speed_kmh'], 2),
            'durationS': round(row['active_duration_ms'] / 1000, 1),
            'kind': row['kind'],
        },
        'raw': [{'lat': p['latitude'], 'lon': p['longitude'], 't': p['elapsed_ms'],
                 'acc': round(p['accuracy_m'], 1)} for p in pts],
        'corrected': [{'lat': p['latitude'], 'lon': p['longitude'], 't': p['elapsed_ms'],
                       'acc': round(p['accuracy_m'], 1)} for p in smoothed],
        'rejected': [{'lat': p['latitude'], 'lon': p['longitude'], 't': p['elapsed_ms'],
                      'acc': round(p['accuracy_m'], 1), 'idx': p['point_index'],
                      'reason': next((r[1] for r in rej1 + rej2 if r[0] == p['point_index']), '')}
                     for p in rejected],
        'stats': {
            'raw': route_stats(pts),
            'corrected': route_stats(smoothed),
            'rejectedAccuracy': sum(1 for r in rej1 if r[1] == 'accuracy'),
            'rejectedSpeed': sum(1 for r in rej1 if r[1] == 'speed'),
            'rejectedInnovation': len(rej2),
        },
    })
    def fmt_time(ms):
        iso = datetime.fromtimestamp((row['started_at_ms'] + ms) / 1000, tz=timezone.utc)
        return iso.strftime('%Y-%m-%dT%H:%M:%S.') + f'{iso.microsecond // 1000:03d}Z'
    name = f'Stopokhod #{sid} corrected'
    trk = '\n'.join(
        f'      <trkpt lat="{p["latitude"]}" lon="{p["longitude"]}"><time>{fmt_time(p["elapsed_ms"])}</time></trkpt>'
        for p in smoothed)
    gpx = f'''<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="Stopokhod route analysis" xmlns="http://www.topografix.com/GPX/1/1">
  <metadata><name>{name}</name></metadata>
  <trk>
    <name>{name}</name>
    <trkseg>
{trk}
    </trkseg>
  </trk>
</gpx>
'''
    with open(os.path.join(GPX_DIR, f'session-{sid}-corrected.gpx'), 'w', encoding='utf-8') as f:
        f.write(gpx)

# Write exact-track files including the user's manual edits (for Google Earth / My Maps).
saved_edits = {}
if os.path.exists('route_edits.json'):
    with open('route_edits.json', encoding='utf-8') as f:
        for e in json.load(f).get('edits', []):
            saved_edits[(e['sessionId'], e['pointIndex'])] = e
for t in tracks:
    sid = t['id']
    pts = [{'latitude': p['lat'], 'longitude': p['lon'], 'elapsed_ms': p['t']}
           for p in t['corrected']]
    for idx, p in enumerate(pts):
        e = saved_edits.get((sid, idx))
        if e:
            p['latitude'] = e['latitude']
            p['longitude'] = e['longitude']
    row = con.execute('select started_at_ms from workout_session where id=?', (sid,)).fetchone()
    start_ms = row['started_at_ms']
    def iso_time(ms):
        iso = datetime.fromtimestamp((start_ms + ms) / 1000, tz=timezone.utc)
        return iso.strftime('%Y-%m-%dT%H:%M:%S.') + f'{iso.microsecond // 1000:03d}Z'
    name = f'Stopokhod #{sid} corrected' + (' + manual edits' if any((sid, i) in saved_edits for i in range(len(pts))) else '')
    trk = '\n'.join(
        f'      <trkpt lat="{p["latitude"]}" lon="{p["longitude"]}"><time>{iso_time(p["elapsed_ms"])}</time></trkpt>'
        for p in pts)
    with open(os.path.join(GPX_DIR, f'session-{sid}-edited.gpx'), 'w', encoding='utf-8') as f:
        f.write(f'''<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="Stopokhod route analysis" xmlns="http://www.topografix.com/GPX/1/1">
  <metadata><name>{name}</name></metadata>
  <trk>
    <name>{name}</name>
    <trkseg>
{trk}
    </trkseg>
  </trk>
</gpx>
''')
    coords = ' '.join(f'{p["longitude"]:.7f},{p["latitude"]:.7f},0' for p in pts)
    first, last = pts[0], pts[-1]
    kml = f'''<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
  <Document>
    <name>{name}</name>
    <Style id="route"><LineStyle><color>ff1aa316</color><width>4</width></LineStyle></Style>
    <Placemark>
      <name>{name}</name>
      <styleUrl>#route</styleUrl>
      <LineString><tessellate>1</tessellate><coordinates>{coords}</coordinates></LineString>
    </Placemark>
    <Placemark><name>Start</name><Point><coordinates>{first["longitude"]:.7f},{first["latitude"]:.7f},0</coordinates></Point></Placemark>
    <Placemark><name>Finish</name><Point><coordinates>{last["longitude"]:.7f},{last["latitude"]:.7f},0</coordinates></Point></Placemark>
  </Document>
</kml>
'''
    with open(os.path.join(GPX_DIR, f'session-{sid}-edited.kml'), 'w', encoding='utf-8') as f:
        f.write(kml)

payload = json.dumps(tracks, ensure_ascii=False)

TEMPLATE = r'''<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Stopokhod route correction review</title>
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  * { box-sizing: border-box; }
  body { margin: 0; font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; background: #f4f6f8; color: #1f2933; }
  .layout { display: grid; grid-template-columns: 380px 1fr; height: 100vh; }
  aside { padding: 16px; overflow-y: auto; background: #fff; border-right: 1px solid #d9e2ec; }
  h1 { font-size: 20px; margin: 0 0 4px; }
  .sub { color: #627d98; font-size: 13px; margin-bottom: 14px; }
  .session { border: 1px solid #d9e2ec; border-radius: 8px; padding: 10px; margin-bottom: 8px; cursor: pointer; }
  .session:hover { border-color: #2f855a; }
  .session.active { border-color: #2f855a; background: #f0fff4; }
  .session .title { font-weight: 600; font-size: 14px; }
  .session .meta { font-size: 12px; color: #486581; margin-top: 4px; }
  .stats { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; margin-top: 8px; font-size: 12px; }
  .stat { background: #f7fafc; border-radius: 6px; padding: 6px; }
  .stat b { display: block; font-size: 14px; }
  .legend { font-size: 12px; margin: 12px 0; line-height: 1.7; }
  .swatch { display: inline-block; width: 22px; height: 3px; vertical-align: middle; margin-right: 6px; }
  .swatch.dot { width: 10px; height: 10px; border-radius: 50%; border: 2px solid #16a34a; background: #fff; }
  #map { height: 100vh; }
  label.toggle { display: flex; gap: 6px; align-items: center; margin: 4px 0; font-size: 13px; }
  .edit-actions { display: flex; flex-wrap: wrap; gap: 6px; margin: 10px 0 4px; }
  .edit-actions button { border: 1px solid #cbd5e1; background: #fff; border-radius: 6px; padding: 6px 10px; font-size: 12px; cursor: pointer; }
  .edit-actions button:hover { border-color: #2f855a; }
  .edit-actions button.primary { background: #2f855a; border-color: #2f855a; color: #fff; }
  .edit-actions a.linkbtn { border: 1px solid #cbd5e1; background: #fff; border-radius: 6px; padding: 6px 10px; font-size: 12px; text-decoration: none; color: #1f2933; }
  .edit-actions a.linkbtn:hover { border-color: #2f855a; }
  .mini-link { display: inline-block; margin-left: 6px; padding: 1px 5px; border: 1px solid #cbd5e1; border-radius: 4px; text-decoration: none; color: #1d4ed8; font-size: 11px; }
  .mini-link:hover { border-color: #1d4ed8; }
  #editStatus { min-height: 18px; font-size: 12px; color: #486581; }
  #editStatus.ok { color: #166534; }
  #editStatus.err { color: #b91c1c; }
  .warn { color: #b91c1c; font-weight: 600; }
  .vertex-dot { width: 10px; height: 10px; border-radius: 50%; background: #fff; border: 2px solid #16a34a; box-shadow: 0 0 2px rgba(0,0,0,.4); }
  .leaflet-marker-icon.vertex-icon { cursor: grab; }
  .leaflet-dragging .leaflet-marker-icon.vertex-icon { cursor: grabbing; }
  .street-label { background: rgba(255,255,255,.82); border: 1px solid #cbd5e1; border-radius: 4px; padding: 1px 4px; font-size: 11px; color: #1e293b; box-shadow: none; }
  .street-label::before { display: none; }
  .building-label { background: rgba(255,255,255,.88); border: 1px solid #93c5fd; border-radius: 4px; padding: 1px 4px; font-size: 10px; color: #1e3a8a; box-shadow: none; }
  .building-label::before { display: none; }
  .leaflet-control-layers { font-size: 12px; }
</style>
</head>
<body>
<div class="layout">
  <aside>
    <h1>Корректировка GPS-маршрутов</h1>
    <div class="sub">Данные из базы приложения (release 1.4.0) · тащите зелёные точки, чтобы поправить траекторию. В правом верхнем углу карты можно переключить подложку: <b>«Спутник»</b> показывает реальные дома, «Схема OSM» — подписи улиц.<br><br>Для точного трека скачайте <b>KML</b> или <b>GPX</b> в карточке маршрута и импортируйте в Google Earth / My Maps / Organic Maps / OsmAnd.</div>
    <div class="legend">
      <div><span class="swatch" style="background:#ef4444"></span>сырой маршрут (как записан)</div>
      <div><span class="swatch" style="background:#16a34a;height:4px"></span>после фильтра + Kalman/RTS</div>
      <div><span class="swatch dot"></span>точки для правки (перетаскиваются)</div>
      <div><span class="swatch" style="background:#f59e0b"></span>отброшенные точки (○)</div>
    </div>
    <label class="toggle"><input type="checkbox" id="showRaw" checked> показывать сырой маршрут</label>
    <label class="toggle"><input type="checkbox" id="showRejected" checked> показывать отброшенные точки</label>
    <label class="toggle"><input type="checkbox" id="editMode" checked> режим правки (показать вершины)</label>
    <div class="edit-actions">
      <button class="primary" id="saveBtn">Сохранить правки</button>
      <button id="resetBtn">Сбросить маршрут</button>
      <button id="downloadBtn">Скачать JSON</button>
    </div>
    <div id="editStatus"></div>
    <div id="sessions"></div>
  </aside>
  <main id="map"></main>
</div>
<script>
const tracks = __TRACKS__;
const osmContext = __OSM__;
const map = L.map('map', { preferCanvas: true, maxZoom: 22 });
// maxNativeZoom makes Leaflet upscale the last existing tile level when zooming past it.
const osmLayer = L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
  maxNativeZoom: 19, maxZoom: 22,
  attribution: '&copy; OpenStreetMap contributors'
});
const satelliteLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
  maxNativeZoom: 18, maxZoom: 22,
  attribution: 'Tiles &copy; Esri &mdash; Source: Esri, Maxar, Earthstar Geographics'
});
const streetLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}', {
  maxNativeZoom: 18, maxZoom: 22,
  attribution: 'Tiles &copy; Esri'
});
const topoLayer = L.tileLayer('https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png', {
  maxNativeZoom: 17, maxZoom: 22,
  attribution: '&copy; OpenStreetMap contributors, SRTM | &copy; OpenTopoMap'
});
const googleSatLayer = L.tileLayer('https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}', {
  maxNativeZoom: 20, maxZoom: 22,
  attribution: 'Tiles &copy; Google'
});
satelliteLayer.addTo(map);
const osmBuildings = L.geoJSON(osmContext.buildings, {
  style: { color: '#2563eb', weight: 1.5, fillColor: '#60a5fa', fillOpacity: 0.18 },
  onEachFeature: (feature, layer) => {
    const p = feature.properties || {};
    const label = [p.street, p.housenumber].filter(Boolean).join(' ');
    if (label) {
      layer.bindTooltip(label, { permanent: true, direction: 'center', className: 'building-label' });
    }
    if (label || p.name) layer.bindPopup(`<b>${p.name || 'Дом'}</b><br>${label}`);
  }
});
const streetLabels = L.layerGroup();
(osmContext.streets || []).forEach(s => {
  L.marker([s.lat, s.lon], {
    interactive: false,
    icon: L.divIcon({ className: '', html: `<div class="street-label">${s.name}</div>`, iconSize: [1, 1], iconAnchor: [0, 0] })
  }).addTo(streetLabels);
});
streetLabels.addTo(map);
L.control.layers(
  {
    'Спутник (дома)': satelliteLayer,
    'Схема OSM': osmLayer,
    'Улицы (Esri)': streetLayer,
    'Топо (OpenTopoMap)': topoLayer,
    'Google спутник': googleSatLayer
  },
  {
    'Здания OSM': osmBuildings,
    'Названия улиц OSM': streetLabels
  },
  { position: 'topright', collapsed: false }
).addTo(map);
const baseLayer = L.layerGroup().addTo(map);
const handleLayer = L.layerGroup().addTo(map);
let active = null;
let correctedLine = null;
let handles = [];
let edits = {}; // key "sessionId:pointIndex" -> edit object
let saveTimer = null;

const showRaw = document.getElementById('showRaw');
const showRejected = document.getElementById('showRejected');
const editMode = document.getElementById('editMode');
const sessionsEl = document.getElementById('sessions');
const statusEl = document.getElementById('editStatus');

function fmt(n) { return new Intl.NumberFormat('ru-RU').format(n); }
function key(t, idx) { return t.id + ':' + idx; }
function hav(lat1, lon1, lat2, lon2) {
  const R = 6371000, rad = Math.PI / 180;
  const p1 = lat1 * rad, p2 = lat2 * rad;
  const dp = (lat2 - lat1) * rad, dl = (lon2 - lon1) * rad;
  const a = Math.sin(dp / 2) ** 2 + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) ** 2;
  return 2 * R * Math.asin(Math.min(1, Math.sqrt(a)));
}
function pointLat(t, idx) {
  const e = edits[key(t, idx)];
  return e ? e.latitude : t.corrected[idx].lat;
}
function pointLon(t, idx) {
  const e = edits[key(t, idx)];
  return e ? e.longitude : t.corrected[idx].lon;
}
function currentPoints(t) {
  return t.corrected.map((p, idx) => ({
    latitude: pointLat(t, idx),
    longitude: pointLon(t, idx),
    elapsed_ms: p.t,
    accuracy_m: p.acc
  }));
}
function sampleForLinks(points, maxPoints) {
  if (points.length <= maxPoints) return points;
  const out = [];
  const step = (points.length - 1) / (maxPoints - 1);
  for (let i = 0; i < maxPoints; i++) out.push(points[Math.round(i * step)]);
  return out;
}
function computeStats(points) {
  if (points.length < 2) return { points: points.length, lengthM: 0, maxKmh: 0, medianKmh: 0 };
  let dist = 0; const speeds = [];
  for (let i = 1; i < points.length; i++) {
    const a = points[i - 1], b = points[i];
    const d = hav(a.latitude, a.longitude, b.latitude, b.longitude);
    const dt = Math.max((b.elapsed_ms - a.elapsed_ms) / 1000, 0.001);
    dist += d; speeds.push(d / dt * 3.6);
  }
  speeds.sort((a, b) => a - b);
  return {
    points: points.length,
    lengthM: Math.round(dist * 10) / 10,
    maxKmh: Math.round(speeds[speeds.length - 1] * 10) / 10,
    medianKmh: Math.round(speeds[Math.floor(speeds.length / 2)] * 100) / 100
  };
}
function refreshStats(t) {
  t.stats.corrected = computeStats(currentPoints(t));
}
function sessionEditCount(sid) {
  return Object.values(edits).filter(e => e.sessionId === sid).length;
}
function renderList() {
  sessionsEl.innerHTML = '';
  tracks.forEach(t => {
    const div = document.createElement('div');
    div.className = 'session' + (active && active.id === t.id ? ' active' : '');
    const raw = t.stats.raw, cor = t.stats.corrected;
    const editCount = sessionEditCount(t.id);
    const rejectedTotal = t.stats.rejectedAccuracy + t.stats.rejectedSpeed + t.stats.rejectedInnovation;
    div.innerHTML = `
      <div class="title">${t.label}${editCount ? ' · правок: ' + editCount : ''}</div>
      <div class="meta">${fmt(t.workout.steps)} шагов · ${t.workout.durationS} с · GPS-дистанция ${t.workout.distanceRawM} м
        <a class="mini-link" href="corrected/session-${t.id}-edited.kml" download onclick="event.stopPropagation()">KML</a>
        <a class="mini-link" href="corrected/session-${t.id}-edited.gpx" download onclick="event.stopPropagation()">GPX</a>
      </div>
      <div class="stats">
        <div class="stat">Сырой путь<b>${raw.lengthM} м</b></div>
        <div class="stat">После коррекции<b>${cor.lengthM} м</b></div>
        <div class="stat">Макс. скорость сырая<b class="warn">${raw.maxKmh} км/ч</b></div>
        <div class="stat">Макс. скорость после<b>${cor.maxKmh} км/ч</b></div>
        <div class="stat">Отброшено<b>${rejectedTotal} / ${raw.points}</b></div>
        <div class="stat">Точек осталось<b>${cor.points}</b></div>
      </div>`;
    div.onclick = () => select(t.id);
    sessionsEl.appendChild(div);
  });
}
function updatePolyline() {
  if (!correctedLine || !active) return;
  correctedLine.setLatLngs(active.corrected.map((p, idx) => [pointLat(active, idx), pointLon(active, idx)]));
}
function rebuildHandles() {
  handleLayer.clearLayers();
  handles = [];
  if (!active || !editMode.checked) return;
  active.corrected.forEach((p, idx) => {
    const marker = L.marker([pointLat(active, idx), pointLon(active, idx)], {
      draggable: true,
      icon: L.divIcon({ className: 'vertex-icon', html: '<div class="vertex-dot"></div>', iconSize: [10, 10], iconAnchor: [5, 5] })
    });
    marker.bindTooltip(`#${idx} · t=${p.t} мс · acc=${p.acc} м`, { direction: 'top', offset: [0, -6] });
    marker.on('drag', () => {
      const ll = marker.getLatLng();
      applyDrag(active, idx, ll.lat, ll.lng, false);
    });
    marker.on('dragend', () => {
      const ll = marker.getLatLng();
      applyDrag(active, idx, ll.lat, ll.lng, true);
    });
    marker.addTo(handleLayer);
    handles.push(marker);
  });
}
function applyDrag(t, idx, lat, lon, persist) {
  const orig = t.corrected[idx];
  const shift = hav(orig.lat, orig.lon, lat, lon);
  edits[key(t, idx)] = {
    sessionId: t.id,
    pointIndex: idx,
    elapsedMs: orig.t,
    accuracyMeters: orig.acc,
    originalLatitude: orig.lat,
    originalLongitude: orig.lon,
    latitude: lat,
    longitude: lon,
    shiftMeters: Math.round(shift * 10) / 10
  };
  updatePolyline();
  if (persist) {
    refreshStats(t);
    renderList();
    setStatus(`Правка #${idx}: сдвиг ${Math.round(shift * 10) / 10} м — сохраняю…`, '');
    scheduleSave();
  }
}
function select(id) {
  active = tracks.find(t => t.id === id);
  refreshStats(active);
  renderList();
  baseLayer.clearLayers();
  handleLayer.clearLayers();
  const rawLine = L.polyline(active.raw.map(p => [p.lat, p.lon]), {
    color: '#ef4444', weight: 2, opacity: 0.65, dashArray: '5,5'
  });
  correctedLine = L.polyline(active.corrected.map((p, idx) => [pointLat(active, idx), pointLon(active, idx)]), {
    color: '#16a34a', weight: 4, opacity: 0.9
  });
  if (showRaw.checked) rawLine.addTo(baseLayer);
  correctedLine.addTo(baseLayer);
  if (showRejected.checked) {
    active.rejected.forEach(p => {
      L.circleMarker([p.lat, p.lon], {
        radius: 5, color: '#f59e0b', weight: 2, fillColor: '#fde68a', fillOpacity: 0.9
      }).bindPopup(`<b>Отброшена точка #${p.idx}</b><br>t = ${p.t} мс<br>accuracy = ${p.acc} м<br>причина: ${p.reason}`)
        .addTo(baseLayer);
    });
  }
  const start = active.corrected[0], finish = active.corrected[active.corrected.length - 1];
  L.circleMarker([pointLat(active, 0), pointLon(active, 0)], { radius: 6, color: '#0f766e', fillColor: '#99f6e4', fillOpacity: 1 })
    .bindPopup('Старт').addTo(baseLayer);
  L.circleMarker([pointLat(active, active.corrected.length - 1), pointLon(active, active.corrected.length - 1)], { radius: 6, color: '#7c2d12', fillColor: '#fdba74', fillOpacity: 1 })
    .bindPopup('Финиш').addTo(baseLayer);
  rebuildHandles();
  map.fitBounds(correctedLine.getBounds(), { padding: [30, 30] });
}
function editsPayload() {
  return {
    protocol: 'stopokhod.route-edits',
    protocolVersion: 1,
    updatedAtEpochMs: Date.now(),
    base: 'Kalman+RTS v1 (Python prototype)',
    edits: Object.values(edits)
  };
}
function setStatus(text, cls) {
  statusEl.textContent = text;
  statusEl.className = cls || '';
}
async function saveEdits() {
  const payload = editsPayload();
  try {
    const res = await fetch('/api/edits', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    setStatus(`Сохранено на ПК: правок ${payload.edits.length} · ${new Date().toLocaleTimeString('ru-RU')}`, 'ok');
  } catch (e) {
    setStatus('Не удалось сохранить на сервер (' + e.message + '). Используйте «Скачать JSON».', 'err');
  }
}
function scheduleSave() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(saveEdits, 350);
}
async function loadEdits() {
  try {
    const res = await fetch('/api/edits', { cache: 'no-store' });
    if (!res.ok) return;
    const data = await res.json();
    const list = Array.isArray(data) ? data : (data.edits || []);
    list.forEach(e => { edits[e.sessionId + ':' + e.pointIndex] = e; });
    tracks.forEach(refreshStats);
    if (active) select(active.id); else renderList();
    if (list.length) setStatus(`Загружены сохранённые правки: ${list.length}`, 'ok');
  } catch (e) { /* static server or first run */ }
}
document.getElementById('saveBtn').onclick = saveEdits;
document.getElementById('resetBtn').onclick = () => {
  if (!active) return;
  const sid = active.id;
  Object.keys(edits).forEach(k => { if (edits[k].sessionId === sid) delete edits[k]; });
  refreshStats(active);
  renderList();
  select(sid);
  setStatus('Правки маршрута сброшены', 'ok');
  saveEdits();
};
document.getElementById('downloadBtn').onclick = () => {
  const blob = new Blob([JSON.stringify(editsPayload(), null, 2)], { type: 'application/json' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'route_edits.json';
  a.click();
  URL.revokeObjectURL(a.href);
};
showRaw.onchange = () => active && select(active.id);
showRejected.onchange = () => active && select(active.id);
editMode.onchange = () => rebuildHandles();
renderList();
if (tracks.length) select(tracks[tracks.length - 1].id);
loadEdits();
</script>
</body>
</html>
'''
try:
    with open('osm_context.json', encoding='utf-8') as f:
        osm_payload = f.read()
except FileNotFoundError:
    osm_payload = '{"buildings":{"type":"FeatureCollection","features":[]},"streets":[]}'
html = TEMPLATE.replace('__TRACKS__', payload).replace('__OSM__', osm_payload)
with open(OUT, 'w', encoding='utf-8') as f:
    f.write(html)
print(f'Wrote {OUT} with {len(tracks)} tracks; corrected GPX in {GPX_DIR}/')
for t in tracks:
    r, c = t['stats']['raw'], t['stats']['corrected']
    print(f"  #{t['id']}: raw {r['lengthM']}m / {r['maxKmh']}km/h -> corrected {c['lengthM']}m / {c['maxKmh']}km/h, rejected {t['stats']['rejectedAccuracy']}+{t['stats']['rejectedSpeed']}+{t['stats']['rejectedInnovation']}")
