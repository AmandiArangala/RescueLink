"use client";

import { useEffect, useState } from "react";
import { MapContainer, TileLayer, Marker, useMapEvents } from "react-leaflet";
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
}

function ClickHandler({ onSelect }: { onSelect: (ll: LatLng) => void }) {
  useMapEvents({ click: (e) => onSelect({ lat: e.latlng.lat, lng: e.latlng.lng }) });
  return null;
}

async function reverseGeocode(lat: number, lng: number): Promise<string> {
  try {
    const res = await fetch(
      `https://nominatim.openstreetmap.org/reverse?lat=${lat}&lon=${lng}&format=json`,
      { headers: { "Accept-Language": "en" } }
    );
    const data = await res.json();
    return data.display_name ?? `${lat.toFixed(5)}, ${lng.toFixed(5)}`;
  } catch {
    return `${lat.toFixed(5)}, ${lng.toFixed(5)}`;
  }
}

// Default centre: University of Moratuwa
const DEFAULT_CENTER: LatLng = { lat: 6.7954, lng: 79.9009 };

export default function MapPickerInner({ onLocationSelect, initialCoords }: Props) {
  const [marker, setMarker] = useState<LatLng | null>(initialCoords ?? null);
  const [loading, setLoading] = useState(false);

  const handleMapClick = async (ll: LatLng) => {
    setMarker(ll);
    setLoading(true);
    const address = await reverseGeocode(ll.lat, ll.lng);
    setLoading(false);
    onLocationSelect(address, ll);
  };

  const handleGeolocate = () => {
    if (!navigator.geolocation) return;
    setLoading(true);
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const ll = { lat: pos.coords.latitude, lng: pos.coords.longitude };
        setMarker(ll);
        const address = await reverseGeocode(ll.lat, ll.lng);
        setLoading(false);
        onLocationSelect(address, ll);
      },
      () => setLoading(false),
      { timeout: 8000 }
    );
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
          {marker && <Marker position={[marker.lat, marker.lng]} />}
        </MapContainer>

        {/* Use my location button — floats over the map */}
        <button
          type="button"
          onClick={handleGeolocate}
          disabled={loading}
          className="absolute bottom-3 right-3 z-[1000] flex items-center gap-1.5 rounded-lg bg-white px-3 py-1.5 text-xs font-medium shadow-md border border-border hover:bg-secondary transition-colors disabled:opacity-60"
        >
          {loading ? (
            <span className="size-3.5 animate-spin rounded-full border-2 border-primary border-t-transparent inline-block" />
          ) : (
            <svg className="size-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
              <circle cx="12" cy="12" r="3" /><path d="M12 2v3M12 19v3M2 12h3M19 12h3" />
            </svg>
          )}
          {loading ? "Locating…" : "Use my location"}
        </button>
      </div>

      <p className="text-xs text-muted-foreground text-center">
        Click anywhere on the map to pin your location, or use the button to detect it automatically.
      </p>
    </div>
  );
}
