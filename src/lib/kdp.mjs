/** Reject private report fields even when the template would ignore them. */
export function validateKdpReport(report) {
  const catalogue = report?.catalogue;
  const fields = ["checkedAt", "liveWorks", "source", "titles", "totalWorks"];
  if (!catalogue || Object.keys(report).length !== 1 ||
      Object.keys(catalogue).sort().join() !== fields.join() ||
      !Array.isArray(catalogue.titles) ||
      !catalogue.titles.every(title => typeof title === "string" && title.trim()) ||
      new Set(catalogue.titles).size !== catalogue.titles.length ||
      catalogue.liveWorks !== catalogue.titles.length ||
      !Number.isSafeInteger(catalogue.totalWorks) || catalogue.totalWorks < 1 ||
      catalogue.liveWorks > catalogue.totalWorks ||
      typeof catalogue.source !== "string" || !catalogue.source.trim() ||
      !Number.isFinite(Date.parse(catalogue.checkedAt))) {
    throw new Error("KDP catalogue must contain public title and publication details only");
  }
  return report;
}
