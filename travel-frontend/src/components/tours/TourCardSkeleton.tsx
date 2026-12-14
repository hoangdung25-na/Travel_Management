export function TourCardSkeleton() {
  return (
    <div className="rounded-2xl border border-[#e7e0d3] bg-white overflow-hidden animate-pulse flex flex-col h-full">
      <div className="aspect-[16/10] w-full bg-stone-200/80" />
      <div className="p-4 flex-1 flex flex-col justify-between space-y-3">
        <div className="space-y-2">
          <div className="h-4 w-11/12 bg-stone-200 rounded" />
          <div className="h-4 w-3/4 bg-stone-200 rounded" />
        </div>
        <div className="space-y-2 py-1">
          <div className="h-3.5 w-2/3 bg-stone-100 rounded" />
          <div className="h-3.5 w-1/2 bg-stone-100 rounded" />
          <div className="flex gap-1.5 pt-0.5">
            <div className="h-5 w-12 bg-stone-100 rounded-md" />
            <div className="h-5 w-12 bg-stone-100 rounded-md" />
          </div>
        </div>
        <div className="pt-3 border-t border-dashed border-[#e7e0d3] flex items-end justify-between">
          <div className="space-y-1.5">
            <div className="h-2.5 w-10 bg-stone-100 rounded" />
            <div className="h-5 w-24 bg-stone-200 rounded" />
          </div>
          <div className="h-9 w-20 bg-stone-200 rounded-xl" />
        </div>
      </div>
    </div>
  );
}
