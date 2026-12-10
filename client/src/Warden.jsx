import ReviewWorkspace from "./staff/ReviewWorkspace";
import { ROLES } from "./staff/roles";

export default function Warden() {
  return <ReviewWorkspace role={ROLES.warden} />;
}
