"use client";

import { useEffect, useRef } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";

// Fix Leaflet's broken default icon paths when bundled with webpack/Next.js
delete (L.Icon.Default.prototype as unknown as Record<string, unknown>)._getIconUrl;
L.Icon.Default.mergeOptions({
  iconUrl: "https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png",
  iconRetinaUrl: "https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon-2x.png",
  shadowUrl: "https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png",
});

interface LatLng { lat: number; lng: number }

interface Props {
  onLocationSelect: (address: string, coords: LatLng) => void;
  initialCoords?: LatLng;
  /** A position found elsewhere (e.g. "Use my current location"): pinned and centred on. */
  focus?: LatLng;
}

async function reverseGeocode(lat: number, lng: number): Promise<string> {
  try {
    const res = await fetch(
      `https://nominatim.openstreetmap.org/reverse?lat=${lat}&lon=${lng}&format=json`,
      { headers: { "Accept-Language": "en" } }
    );
    const data = await res.json();
    const coords = `${lat.toFixed(5)}, ${lng.toFixed(5)}`;
    if (!data.display_name) return coords;
    // Keep the coordinates for the dispatcher; the backend accepts at most 255 characters.
    const room = 255 - coords.length - 3;
    const place: string = data.display_name.length > room
      ? `${data.display_name.slice(0, room - 1).trimEnd()}…`
      : data.display_name;
    return `${place} (${coords})`;
  } catch {
    return `${lat.toFixed(5)}, ${lng.toFixed(5)}`;
  }
}

// Default centre: University of Moratuwa
const DEFAULT_CENTER: LatLng = { lat: 6.7954, lng: 79.9009 };

export default function MapPickerInner({ onLocationSelect, initialCoords, focus }: Props) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const markerRef = useRef<L.Marker | null>(null);
  const pinnedRef = useRef<LatLng | null>(initialCoords ?? null);
  const onLocationSelectRef = useRef(onLocationSelect);

  useEffect(() => {
    onLocationSelectRef.current = onLocationSelect;
  });

  const placeMarker = (map: L.Map, coords: LatLng) => {
    pinnedRef.current = coords;
    if (markerRef.current) {
      markerRef.current.setLatLng([coords.lat, coords.lng]);
    } else {
      markerRef.current = L.marker([coords.lat, coords.lng]).addTo(map);
    }
  };

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    let disposed = false;
    const start = focus ?? pinnedRef.current ?? DEFAULT_CENTER;
    const map = L.map(container, {
      center: [start.lat, start.lng],
      zoom: focus ? 16 : 15,
      scrollWheelZoom: true,
    });
    mapRef.current = map;

    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map);

    if (pinnedRef.current) {
      placeMarker(map, pinnedRef.current);
    }

    map.on("click", async (e: L.LeafletMouseEvent) => {
      const ll = { lat: e.latlng.lat, lng: e.latlng.lng };
      placeMarker(map, ll);
      const address = await reverseGeocode(ll.lat, ll.lng);
      if (!disposed) {
        onLocationSelectRef.current(address, ll);
      }
    });

    return () => {
      disposed = true;
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
    };
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  // A detected position moves the pin there and centres the map on it.
  useEffect(() => {
    const map = mapRef.current;
    if (!focus || !map) return;
    const next = { lat: focus.lat, lng: focus.lng };
    placeMarker(map, next);
    map.setView([next.lat, next.lng], Math.max(map.getZoom(), 16));
  }, [focus?.lat, focus?.lng]); // eslint-disable-line react-hooks/exhaustive-deps

  return (
    <div className="space-y-2">
      <div className="relative rounded-xl overflow-hidden border border-border" style={{ height: 280 }}>
        <div ref={containerRef} style={{ height: "100%", width: "100%" }} />
      </div>

      <p className="text-xs text-muted-foreground text-center">
        Click anywhere on the map to pin your location, or use the button to detect it automatically.
      </p>
    </div>
  );
}
