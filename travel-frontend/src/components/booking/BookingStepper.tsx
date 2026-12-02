"use client";

import { Check } from "lucide-react";

export type BookingStepNumber = 1 | 2 | 3 | 4;

interface BookingStepperProps {
  currentStep: BookingStepNumber;
  onStepSelect?: (step: BookingStepNumber) => void;
}

const STEPS: { step: BookingStepNumber; label: string }[] = [
  { step: 1, label: "Chọn dịch vụ" },
  { step: 2, label: "Thông tin khách" },
  { step: 3, label: "Thanh toán" },
  { step: 4, label: "Xác nhận" },
];

export function BookingStepper({ currentStep, onStepSelect }: BookingStepperProps) {
  return (
    <nav aria-label="Tiến trình đặt tour" className="w-full py-2">
      <div className="flex items-center justify-between max-w-4xl mx-auto">
        {STEPS.map((item, idx) => {
          const isCompleted = item.step < currentStep;
          const isActive = item.step === currentStep;
          const canClick = Boolean(onStepSelect && item.step < currentStep && currentStep <= 2);

          return (
            <div key={item.step} className="flex items-center flex-1 last:flex-none">
              <button
                type="button"
                disabled={!canClick}
                onClick={() => canClick && onStepSelect?.(item.step)}
                className={`group flex flex-col items-center gap-2 focus:outline-none ${
                  canClick ? "cursor-pointer" : "cursor-default"
                }`}
              >
                <span
                  className={`w-10 h-10 rounded-full flex items-center justify-center text-sm font-extrabold transition-all ${
                    isCompleted
                      ? "bg-[#0D2B2B] text-[#D4A24C] border-2 border-[#0D2B2B] shadow-sm group-hover:bg-[#123A3A]"
                      : isActive
                        ? "bg-[#E2603F] text-white ring-4 ring-[#E2603F]/20 shadow-md"
                        : "bg-white text-stone-400 border-2 border-[#e7e0d3]"
                  }`}
                >
                  {isCompleted ? <Check size={18} strokeWidth={3} /> : item.step}
                </span>
                <span
                  className={`text-xs sm:text-sm font-bold whitespace-nowrap transition-colors ${
                    isCompleted
                      ? "text-[#0D2B2B]"
                      : isActive
                        ? "text-[#E2603F]"
                        : "text-stone-400"
                  }`}
                >
                  {item.label}
                </span>
              </button>

              {idx < STEPS.length - 1 && (
                <div className="flex-1 mx-3 sm:mx-6 -mt-6">
                  <div
                    className={`h-0.5 w-full rounded-full transition-colors ${
                      item.step < currentStep ? "bg-[#0D2B2B]" : "bg-[#e7e0d3]"
                    }`}
                  />
                </div>
              )}
            </div>
          );
        })}
      </div>
    </nav>
  );
}
