"use client";

import { use } from "react";
import { TourConfigurator } from "@/components/admin/TourConfigurator";

export default function AdminTourDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  return <TourConfigurator mode="edit" tourId={id} />;
}
