import ReviewWorkspace from "./staff/ReviewWorkspace";
import { ROLES } from "./staff/roles";

export default function Deputy_warden_side() {
  return <ReviewWorkspace role={ROLES.deputy} />;
}
