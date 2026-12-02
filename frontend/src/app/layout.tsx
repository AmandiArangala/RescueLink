import type { Metadata, Viewport } from "next";
import { Geist, Geist_Mono } from "next/font/google";
import "./globals.css";

const geistSans = Geist({
  variable: "--font-geist-sans",
  subsets: ["latin"],
});

const geistMono = Geist_Mono({
  variable: "--font-geist-mono",
  subsets: ["latin"],
});

export const metadata: Metadata = {
  title: {
    default: "RescueLink · Ambulance dispatch",
    template: "%s · RescueLink",
  },
  description: "Hospital ambulance emergency dispatch: report, dispatch, respond and track in real time.",
};

export const viewport: Viewport = {
  themeColor: "#ffffff",
};

// Each area brings its own chrome: the public pages a site header and footer,
// the staff consoles an app shell, and the sign-in pages a split panel.
export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html
      lang="en"
      className={`${geistSans.variable} ${geistMono.variable} h-full antialiased`}
    >
      <body className="flex min-h-full flex-col">{children}</body>
    </html>
  );
}
