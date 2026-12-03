"use client";

import { useEffect, useState } from "react";
import { MapContainer, TileLayer, Marker, useMap, useMapEvents } from "react-leaflet";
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

function ClickHandler({ onSelect }: { onSelect: (ll: LatLng) => void }) {
  useMapEvents({ click: (e) => onSelect({ lat: e.latlng.lat, lng: e.latlng.lng }) });
  return null;
}

/** Centre the map on `focus` whenever it changes. */
function FollowFocus({ focus }: { focus?: LatLng }) {
  const map = useMap();
  useEffect(() => {
    if (focus) map.setView([focus.lat, focus.lng], Math.max(map.getZoom(), 16));
  }, [focus?.lat, focus?.lng]); // eslint-disable-line react-hooks/exhaustive-deps
  return null;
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
  const [marker, setMarker] = useState<LatLng | null>(initialCoords ?? null);

  // A detected position moves the pin there (the map follows in FollowFocus).
  useEffect(() => {
    if (!focus) return;
    const next = { lat: focus.lat, lng: focus.lng };
    queueMicrotask(() => setMarker(next));
  }, [focus?.lat, focus?.lng]); // eslint-disable-line react-hooks/exhaustive-deps

  const handleMapClick = async (ll: LatLng) => {
    setMarker(ll);
    const address = await reverseGeocode(ll.lat, ll.lng);
    onLocationSelect(address, ll);
  };

  return (
    <div className="space-y-2">
      <div className="relative rounded-xl overflow-hidden border border-border" style={{ height: 280 }}>
        <MapContainer
          center={[initialCoords?.lat ?? DEFAULT_CENTER.lat, initialCoords?.lng ?? DEFAULT_CENTER.lng]}
          zoom={15}
          style={{ height: "100%", width: "100%" }}
          scrollWheelZoom={true}
        >
          <TileLayer
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          />
          <ClickHandler onSelect={handleMapClick} />
          <FollowFocus focus={focus} />
          {marker && <Marker position={[marker.lat, marker.lng]} />}
        </MapContainer>

      </div>

      <p className="text-xs text-muted-foreground text-center">
        Click anywhere on the map to pin your location, or use the button to detect it automatically.
      </p>
    </div>
  );
}
