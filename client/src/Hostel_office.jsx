import ReviewWorkspace from "./staff/ReviewWorkspace";
import { ROLES } from "./staff/roles";

export default function HostelOffice() {
  return <ReviewWorkspace role={ROLES.office} />;
}
