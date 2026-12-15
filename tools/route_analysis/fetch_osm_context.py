#!/usr/bin/env python3
"""Fetches building footprints and named streets around the recorded routes from the OSM API."""
import json, os, sqlite3, sys, urllib.request, urllib.parse, xml.etree.ElementTree as ET

DB = sys.argv[1] if len(sys.argv) > 1 else 'device_dump/stopokhod.db'
OUT = sys.argv[2] if len(sys.argv) > 2 else 'osm_context.json'
con = sqlite3.connect(DB)
minlat, maxlat, minlon, maxlon = con.execute(
    'select min(latitude),max(latitude),min(longitude),max(longitude) from workout_track_point'
).fetchone()
margin = 0.0015
bbox = (minlon - margin, minlat - margin, maxlon + margin, maxlat + margin)
params = urllib.parse.urlencode({'bbox': ','.join(f'{v:.6f}' for v in bbox)})
url = f'https://api.openstreetmap.org/api/0.6/map?{params}'
print('Fetching', url)
req = urllib.request.Request(url, headers={'User-Agent': 'StopokhodRouteMap/1.0'})
xml_data = urllib.request.urlopen(req, timeout=60).read()
with open('osm_context.xml', 'wb') as f:
    f.write(xml_data)
root = ET.fromstring(xml_data)
nodes = {}
for n in root.findall('node'):
    nodes[n.get('id')] = (float(n.get('lat')), float(n.get('lon')))

buildings = []
streets = {}
for w in root.findall('way'):
    tags = {t.get('k'): t.get('v') for t in w.findall('tag')}
    nds = [nd.get('ref') for nd in w.findall('nd')]
    coords = [nodes[i] for i in nds if i in nodes]
    if len(coords) < 2:
        continue
    if tags.get('building') and len(coords) >= 3:
        ring = coords + ([coords[0]] if coords[0] != coords[-1] else [])
        buildings.append({
            'type': 'Feature',
            'properties': {
                'id': w.get('id'),
                'name': tags.get('name', ''),
                'street': tags.get('addr:street', ''),
                'housenumber': tags.get('addr:housenumber', ''),
                'building': tags.get('building', 'yes'),
            },
            'geometry': {'type': 'Polygon', 'coordinates': [[[lon, lat] for lat, lon in ring]]},
        })
    if tags.get('highway') and tags.get('name'):
        # approximate length by node count; keep the longest segment as label anchor
        anchor = coords[len(coords) // 2]
        prev = streets.get(tags['name'])
        if prev is None or len(coords) > prev['nodes']:
            streets[tags['name']] = {
                'name': tags['name'],
                'lat': anchor[0],
                'lon': anchor[1],
                'nodes': len(coords),
            }

context = {
    'source': 'OpenStreetMap API 0.6, ODbL',
    'bbox': bbox,
    'buildings': {'type': 'FeatureCollection', 'features': buildings},
    'streets': [{'name': s['name'], 'lat': s['lat'], 'lon': s['lon']} for s in streets.values()],
}
with open(OUT, 'w', encoding='utf-8') as f:
    json.dump(context, f, ensure_ascii=False)
print(f'Wrote {OUT}: {len(buildings)} buildings, {len(streets)} named streets')
