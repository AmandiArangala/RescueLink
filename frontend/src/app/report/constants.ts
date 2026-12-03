import type { ComponentType } from "react";
import type { LucideProps } from "lucide-react";
import {
  HeartPulse,
  Wind,
  Car,
  Bandage,
  Brain,
  AlertCircle,
} from "lucide-react";
import type { EmergencyType, ReportFormData } from "@/types";

export interface EmergencyTypeOption {
  type: EmergencyType;
  label: string;
  description: string;
  icon: ComponentType<LucideProps>;
}

export const EMERGENCY_TYPE_OPTIONS: readonly EmergencyTypeOption[] = [
  {
    type: "CARDIAC",
    label: "Cardiac Emergency",
    description: "Severe chest pain, cardiac arrest, suspected heart attack",
    icon: HeartPulse,
  },
  {
    type: "BREATHING",
    label: "Breathing Difficulty",
    description: "Severe shortness of breath, choking, acute asthma",
    icon: Wind,
  },
  {
    type: "ACCIDENT",
    label: "Traffic / Road Accident",
    description: "Vehicle crash, pedestrian collision, entrapment",
    icon: Car,
  },
  {
    type: "INJURY",
    label: "Severe Trauma / Injury",
    description: "Deep lacerations, severe burns, fractures, fall injuries",
    icon: Bandage,
  },
  {
    type: "STROKE",
    label: "Suspected Stroke",
    description: "Facial drooping, arm weakness, slurred speech",
    icon: Brain,
  },
  {
    type: "OTHER",
    label: "Other Emergency",
    description: "Unconsciousness, acute allergic reaction, unexplained distress",
    icon: AlertCircle,
  },
] as const;

export const PREDEFINED_LOCATIONS: readonly string[] = [
  "Main Gate, Galle Road",
  "Faculty of Engineering Complex",
  "University Medical Center",
  "Hostel Village (Block A)",
  "Sports Grounds Pavilion",
  "Library Junction, Campus Rd",
] as const;

export const DEFAULT_REPORT_FORM: ReportFormData = {
  emergencyType: "",
  locationText: "",
  description: "",
  reporterPhone: "",
};

