import { bookingService } from "./booking-service";
import { tourService } from "./tour-service";
import { GuidePassengerVm, TourScheduleVm } from "../types";

export const guideService = {
  getAssignedSchedules: (guideId?: string): Promise<TourScheduleVm[]> =>
    tourService.getAssignedSchedulesForGuide(guideId),

  getScheduleManifest: (scheduleId: string): Promise<GuidePassengerVm[]> =>
    bookingService.getGuideScheduleManifest(scheduleId),

  checkInPassenger: (passengerId: string, checkedIn: boolean): Promise<GuidePassengerVm> =>
    bookingService.checkInPassenger({ passengerId, checkedIn }),
};
